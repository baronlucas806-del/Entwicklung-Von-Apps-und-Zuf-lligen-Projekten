#!/usr/bin/env python3
"""Writes a binary AndroidManifest.xml (AXML) without needing aapt2.

Usage: make_manifest.py OUTPUT
"""
import struct
import sys

ANDROID_NS = "http://schemas.android.com/apk/res/android"

# Attribute name -> framework resource id
RES_IDS = {
    "theme": 0x01010000, "label": 0x01010001, "name": 0x01010003,
    "screenOrientation": 0x0101001E, "configChanges": 0x0101001F,
    "minSdkVersion": 0x0101020C, "versionCode": 0x0101021B,
    "versionName": 0x0101021C, "targetSdkVersion": 0x01010270,
    "hardwareAccelerated": 0x010102D3,
}

T_REF, T_STR, T_DEC, T_HEX, T_BOOL = 0x01, 0x03, 0x10, 0x11, 0x12

# (tag, [(attr, type, value)], children); attr None-namespace if starts with '!'
TREE = ("manifest", [("!package", T_STR, "de.cozybike.world"),
                     ("versionCode", T_DEC, 1), ("versionName", T_STR, "1.0")], [
    ("uses-sdk", [("minSdkVersion", T_DEC, 21), ("targetSdkVersion", T_DEC, 28)], []),
    ("application", [("label", T_STR, "Cozy Bike World"),
                     ("hardwareAccelerated", T_BOOL, True)], [
        ("activity", [("name", T_STR, ".MainActivity"),
                      ("label", T_STR, "Cozy Bike World"),
                      ("theme", T_REF, 0x01030007),  # Theme.NoTitleBar.Fullscreen
                      ("screenOrientation", T_DEC, 6),  # sensorLandscape
                      ("configChanges", T_HEX, 0x4A0)], [
            ("intent-filter", [], [
                ("action", [("name", T_STR, "android.intent.action.MAIN")], []),
                ("category", [("name", T_STR, "android.intent.category.LAUNCHER")], []),
            ]),
        ]),
    ]),
])


def collect(node, attrs, others):
    tag, al, kids = node
    others.append(tag)
    for a, t, v in al:
        if a.startswith("!"):
            others.append(a[1:])
        elif a not in attrs:
            attrs.append(a)
        if t == T_STR:
            others.append(v)
    for k in kids:
        collect(k, attrs, others)


def main(out):
    attrs, others = [], []
    collect(TREE, attrs, others)
    strings = list(attrs)
    for s in others + ["android", ANDROID_NS]:
        if s not in strings:
            strings.append(s)
    idx = {s: i for i, s in enumerate(strings)}

    # string pool (UTF-16)
    data = b""
    offsets = []
    for s in strings:
        offsets.append(len(data))
        enc = s.encode("utf-16-le")
        data += struct.pack("<H", len(s)) + enc + b"\x00\x00"
    while len(data) % 4:
        data += b"\x00"
    hdr = 28
    strings_start = hdr + 4 * len(strings)
    pool = struct.pack("<HHIIIIII", 0x0001, hdr, strings_start + len(data),
                       len(strings), 0, 0, strings_start, 0)
    pool += b"".join(struct.pack("<I", o) for o in offsets) + data

    resmap = struct.pack("<HHI", 0x0180, 8, 8 + 4 * len(attrs))
    resmap += b"".join(struct.pack("<I", RES_IDS[a]) for a in attrs)

    body = b""
    ns_pfx, ns_uri = idx["android"], idx[ANDROID_NS]
    body += struct.pack("<HHIIIII", 0x0100, 16, 24, 1, 0xFFFFFFFF, ns_pfx, ns_uri)

    def emit(node):
        nonlocal body
        tag, al, kids = node
        enc_attrs = []
        for a, t, v in al:
            if a.startswith("!"):
                ns, name = 0xFFFFFFFF, idx[a[1:]]
            else:
                ns, name = ns_uri, idx[a]
            raw = idx[v] if t == T_STR else 0xFFFFFFFF
            if t == T_STR:
                d = idx[v]
            elif t == T_BOOL:
                d = 0xFFFFFFFF if v else 0
            else:
                d = v
            enc_attrs.append((name, struct.pack("<IIIHBBI", ns, name, raw, 8, 0, t, d)))
        # attributes with resource ids must be sorted by resource id
        enc_attrs.sort(key=lambda x: x[0])
        attr_bytes = b"".join(e[1] for e in enc_attrs)
        size = 36 + len(attr_bytes)
        body += struct.pack("<HHIIIIIHHHHHH", 0x0102, 16, size, 1, 0xFFFFFFFF,
                            0xFFFFFFFF, idx[tag], 20, 20, len(enc_attrs), 0, 0, 0)
        body += attr_bytes
        for k in kids:
            emit(k)
        body += struct.pack("<HHIIIII", 0x0103, 16, 24, 1, 0xFFFFFFFF,
                            0xFFFFFFFF, idx[tag])

    emit(TREE)
    body += struct.pack("<HHIIIII", 0x0101, 16, 24, 1, 0xFFFFFFFF, ns_pfx, ns_uri)

    content = pool + resmap + body
    with open(out, "wb") as f:
        f.write(struct.pack("<HHI", 0x0003, 8, 8 + len(content)) + content)


if __name__ == "__main__":
    main(sys.argv[1])
