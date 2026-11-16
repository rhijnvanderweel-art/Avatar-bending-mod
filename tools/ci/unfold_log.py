#!/usr/bin/env python3
"""Turns a saved GitHub job log into plain text: python3 tools/ci/unfold_log.py <in> <out>.

<in> is either the JSON the GitHub MCP tool get_job_logs saved (its "logs_content") or a raw log. The inspect workflow
folds 30 output lines into one log line joined by U+2424; this splits them again and strips the timestamps.
"""
import json
import re
import sys

raw = open(sys.argv[1], encoding='utf-8').read()
try:
    txt = json.loads(raw).get('logs_content') or ''
except Exception:
    txt = raw
lines = [re.sub(r'^\d{4}-\d\d-\d\dT[\d:.]+Z ', '', l) for l in txt.replace('␤', '\n').split('\n')]
open(sys.argv[2], 'w', encoding='utf-8').write('\n'.join(lines))
