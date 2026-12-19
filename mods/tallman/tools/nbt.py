"""Tiny NBT reader/writer for structure templates (gzip, big-endian).

Python values map to tags like this when writing:
  Byte(int), Short(int), int -> Int, Long(int), float -> Float, Double(float),
  str -> String, dict -> Compound, list -> List (element type from the first item),
  IntArray(list).
"""
import gzip
import struct


class Byte(int): pass
class Short(int): pass
class Long(int): pass
class Double(float): pass
class IntArray(list): pass


END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


def _tag_of(v):
    if isinstance(v, bool): return BYTE
    if isinstance(v, Byte): return BYTE
    if isinstance(v, Short): return SHORT
    if isinstance(v, Long): return LONG
    if isinstance(v, IntArray): return INT_ARRAY
    if isinstance(v, int): return INT
    if isinstance(v, Double): return DOUBLE
    if isinstance(v, float): return FLOAT
    if isinstance(v, str): return STRING
    if isinstance(v, dict): return COMPOUND
    if isinstance(v, list): return LIST
    raise TypeError(type(v))


def _w_str(out, s):
    b = s.encode("utf-8")
    out += struct.pack(">H", len(b)) + b


def _w_payload(out, t, v):
    if t == BYTE: out += struct.pack(">b", int(v))
    elif t == SHORT: out += struct.pack(">h", v)
    elif t == INT: out += struct.pack(">i", v)
    elif t == LONG: out += struct.pack(">q", v)
    elif t == FLOAT: out += struct.pack(">f", v)
    elif t == DOUBLE: out += struct.pack(">d", v)
    elif t == STRING: _w_str(out, v)
    elif t == INT_ARRAY:
        out += struct.pack(">i", len(v))
        for i in v: out += struct.pack(">i", i)
    elif t == LIST:
        et = _tag_of(v[0]) if v else END
        out += struct.pack(">bi", et, len(v))
        for item in v: _w_payload(out, et, item)
    elif t == COMPOUND:
        for k, item in v.items():
            it = _tag_of(item)
            out += struct.pack(">b", it)
            _w_str(out, k)
            _w_payload(out, it, item)
        out += b"\x00"


def write(path, root):
    out = bytearray()
    out += struct.pack(">b", COMPOUND)
    _w_str(out, "")
    _w_payload(out, COMPOUND, root)
    # mtime=0 keeps the file identical from run to run
    with open(path, "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0, filename="") as f:
        f.write(bytes(out))


def read(path):
    data = gzip.open(path).read()
    pos = [0]

    def take(fmt):
        n = struct.calcsize(fmt)
        r = struct.unpack_from(fmt, data, pos[0])
        pos[0] += n
        return r[0]

    def rstr():
        n = take(">H")
        s = data[pos[0]:pos[0] + n].decode("utf-8")
        pos[0] += n
        return s

    def payload(t):
        if t == BYTE: return take(">b")
        if t == SHORT: return take(">h")
        if t == INT: return take(">i")
        if t == LONG: return take(">q")
        if t == FLOAT: return take(">f")
        if t == DOUBLE: return take(">d")
        if t == BYTE_ARRAY:
            n = take(">i"); r = data[pos[0]:pos[0] + n]; pos[0] += n; return r
        if t == STRING: return rstr()
        if t == LIST:
            et = take(">b"); n = take(">i"); return [payload(et) for _ in range(n)]
        if t == COMPOUND:
            d = {}
            while True:
                it = take(">b")
                if it == END: return d
                k = rstr(); d[k] = payload(it)
        if t == INT_ARRAY:
            n = take(">i"); return [take(">i") for _ in range(n)]
        if t == LONG_ARRAY:
            n = take(">i"); return [take(">q") for _ in range(n)]
        raise ValueError(t)

    take(">b"); rstr()
    return payload(COMPOUND)
