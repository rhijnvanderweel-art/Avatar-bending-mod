"""Pulls the in-game screenshots the build workflow's shots job printed (decision 127: a commit message with [shots] in
it) out of its job log and writes them as JPEG files to look at with the Read tool. The job prints each picture as
base64 between 'SHOT-BEGIN <name>' and 'SHOT-END <name>' lines. Usage, after get_job_logs saved the log and
tools/ci/unfold_log.py unfolded it:  python3 tools/ci/extract_shots.py <unfolded log> <out dir>"""
import base64, re, sys
from pathlib import Path
log, out = Path(sys.argv[1]), Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
name, buf = None, []
for line in log.read_text(errors="replace").splitlines():
    line = re.sub(r"^\S*Z\s", "", line).strip()  # the time stamp GitHub puts before each line
    m = re.match(r"SHOT-BEGIN (\S+)", line)
    if m:
        name, buf = m.group(1), []
        continue
    if name and line.startswith("SHOT-END"):
        (out / name).write_bytes(base64.b64decode("".join(buf)))
        print("wrote", out / name)
        name = None
        continue
    if name:
        buf.append(line)
