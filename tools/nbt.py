"""
A tiny NBT writer (big endian, gzip) for structure templates. Values are Python types wrapped where the NBT type is
not obvious: dict = compound, str = string, Int/Byte/Double/... wrappers, List(tag_type, items).
"""
from __future__ import annotations

import gzip
import struct
from pathlib import Path

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Tag:
    tag = END

    def __init__(self, value):
        self.value = value


class Byte(Tag):
    tag = BYTE


class Short(Tag):
    tag = SHORT


class Int(Tag):
    tag = INT


class Long(Tag):
    tag = LONG


class Float(Tag):
    tag = FLOAT


class Double(Tag):
    tag = DOUBLE


class List(Tag):
    tag = LIST

    def __init__(self, item_tag: int, items):
        super().__init__(list(items))
        self.item_tag = item_tag


def _tag_of(v) -> int:
    if isinstance(v, Tag):
        return v.tag
    if isinstance(v, dict):
        return COMPOUND
    if isinstance(v, str):
        return STRING
    if isinstance(v, bool):
        return BYTE
    if isinstance(v, int):
        return INT
    if isinstance(v, float):
        return DOUBLE
    raise TypeError(f"no NBT type for {v!r}")


def _payload(out: bytearray, v, tag: int) -> None:
    if isinstance(v, Tag) and not isinstance(v, List):
        v = v.value
    if tag == BYTE:
        out += struct.pack(">b", int(v))
    elif tag == SHORT:
        out += struct.pack(">h", v)
    elif tag == INT:
        out += struct.pack(">i", v)
    elif tag == LONG:
        out += struct.pack(">q", v)
    elif tag == FLOAT:
        out += struct.pack(">f", v)
    elif tag == DOUBLE:
        out += struct.pack(">d", v)
    elif tag == STRING:
        b = v.encode("utf-8")
        out += struct.pack(">H", len(b)) + b
    elif tag == LIST:
        items = v.value
        out += struct.pack(">bi", v.item_tag if items else END, len(items))
        for item in items:
            _payload(out, item, v.item_tag)
    elif tag == COMPOUND:
        for key, val in v.items():
            t = _tag_of(val)
            out += struct.pack(">b", t)
            _payload(out, key, STRING)
            _payload(out, val, t)
        out += struct.pack(">b", END)
    else:
        raise ValueError(tag)


def write(path: Path, root: dict) -> None:
    out = bytearray()
    out += struct.pack(">b", COMPOUND)
    _payload(out, "", STRING)
    _payload(out, root, COMPOUND)
    path.parent.mkdir(parents=True, exist_ok=True)
    # a fixed mtime keeps the files byte-identical between runs
    with open(path, "wb") as f:
        with gzip.GzipFile(fileobj=f, mode="wb", mtime=0) as gz:
            gz.write(bytes(out))
