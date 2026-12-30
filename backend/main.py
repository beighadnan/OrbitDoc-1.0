import asyncio
import os
import shutil
import tempfile
from enum import Enum
from pathlib import Path
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.responses import FileResponse
from starlette.background import BackgroundTask

app = FastAPI(title="File Compression API")

MAX_FILE_SIZE_BYTES = 150 * 1024 * 1024  # 150 MB limit
VIDEO_EXTENSIONS = {".mp4", ".mov", ".mkv", ".webm", ".avi"}
PDF_EXTENSIONS = {".pdf"}

class Preset(str, Enum):
    light = "light"
    balanced = "balanced"
    strong = "strong"

VIDEO_PRESETS = {
    Preset.light: {
        "crf": "23",
        "speed": "medium",
        "audio_bitrate": "128k",
        "vf": "scale=trunc(iw/2)*2:trunc(ih/2)*2",
    },
    Preset.balanced: {
        "crf": "28",
        "speed": "medium",
        "audio_bitrate": "96k",
        # Caps long edge at 1280px (720p) for both landscape and portrait phone videos
        "vf": "scale='if(gte(iw,ih),trunc(min(1280,iw)/2)*2,-2)':'if(gte(iw,ih),-2,trunc(min(1280,ih)/2)*2)'",
    },
    Preset.strong: {
        "crf": "33",
        "speed": "fast",
        "audio_bitrate": "64k",
        # Caps long edge at 854px (480p) for both landscape and portrait phone videos
        "vf": "scale='if(gte(iw,ih),trunc(min(854,iw)/2)*2,-2)':'if(gte(iw,ih),-2,trunc(min(854,ih)/2)*2)'",
    },
}

PDF_PRESETS = {
    Preset.light: "/printer",
    Preset.balanced: "/ebook",
    Preset.strong: "/screen",
}

async def run_command(cmd: list[str]) -> None:
    process = await asyncio.create_subprocess_exec(
        *cmd,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )
    _, stderr = await process.communicate()
    if process.returncode != 0:
        raise RuntimeError(stderr.decode(errors="ignore")[-500:])

async def compress_video(input_path: Path, output_path: Path, preset: Preset) -> None:
    cfg = VIDEO_PRESETS[preset]
    cmd = [
        "ffmpeg",
        "-y",
        "-i", str(input_path),
        "-c:v", "libx264",
        "-crf", cfg["crf"],
        "-preset", cfg["speed"],
        "-vf", cfg["vf"],
        "-pix_fmt", "yuv420p",
        "-c:a", "aac",
        "-b:a", cfg["audio_bitrate"],
        "-movflags", "+faststart",  # Enables instant playback on Android
        str(output_path),
    ]
    await run_command(cmd)

async def compress_pdf(input_path: Path, output_path: Path, preset: Preset) -> None:
    cmd = [
        "gs",
        "-dSAFER",  # Mandatory security sandbox for untrusted PDFs
        "-sDEVICE=pdfwrite",
        "-dCompatibilityLevel=1.4",
        f"-dPDFSETTINGS={PDF_PRESETS[preset]}",
        "-dNOPAUSE",
        "-dQUIET",
        "-dBATCH",
        f"-sOutputFile={output_path}",
        str(input_path),
    ]
    await run_command(cmd)

@app.post("/compress")
async def compress_file(
    file: UploadFile = File(...),
    preset: Preset = Form(Preset.balanced),
):
    original_name = Path(file.filename or "upload").name
    ext = Path(original_name).suffix.lower()
    if ext not in VIDEO_EXTENSIONS and ext not in PDF_EXTENSIONS:
        raise HTTPException(
            status_code=400,
            detail=f"Unsupported file type '{ext}'. Allowed: video or PDF.",
        )

    temp_dir = Path(tempfile.mkdtemp(prefix="compress_"))
    input_path = temp_dir / f"input{ext}"

    try:
        # Stream upload to disk in 1 MB chunks to protect server RAM
        total_bytes = 0
        with input_path.open("wb") as buffer:
            while chunk := await file.read(1024 * 1024):
                total_bytes += len(chunk)
                if total_bytes > MAX_FILE_SIZE_BYTES:
                    raise HTTPException(
                        status_code=413,
                        detail="File exceeds the 150 MB size limit.",
                    )
                buffer.write(chunk)

        is_video = ext in VIDEO_EXTENSIONS
        out_ext = ".mp4" if is_video else ".pdf"
        media_type = "video/mp4" if is_video else "application/pdf"
        output_path = temp_dir / f"compressed_{Path(original_name).stem}{out_ext}"

        if is_video:
            await compress_video(input_path, output_path, preset)
        else:
            await compress_pdf(input_path, output_path, preset)

        original_size = input_path.stat().st_size
        compressed_size = output_path.stat().st_size

        # Fallback: if compression didn't save space, return the original file
        skipped = compressed_size >= original_size
        file_to_send = input_path if skipped else output_path
        final_size = original_size if skipped else compressed_size
        download_name = original_name if skipped else output_path.name

        return FileResponse(
            path=file_to_send,
            media_type=media_type,
            filename=download_name,
            headers={
                "X-Original-Size": str(original_size),
                "X-Compressed-Size": str(final_size),
                "X-Compression-Skipped": str(skipped).lower(),
            },
            # Clean up temporary folder only after the file finishes streaming
            background=BackgroundTask(shutil.rmtree, temp_dir, ignore_errors=True),
        )

    except HTTPException:
        shutil.rmtree(temp_dir, ignore_errors=True)
        raise
    except Exception as exc:
        shutil.rmtree(temp_dir, ignore_errors=True)
        raise HTTPException(status_code=500, detail=f"Compression failed: {exc}")
