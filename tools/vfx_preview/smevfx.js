(function (global) {
  const MAGIC = "SMEVFX";

  function Reader(buffer) {
    this.view = new DataView(buffer);
    this.pos = 0;
  }
  Reader.prototype.u8 = function () { return this.view.getUint8(this.pos++); };
  Reader.prototype.u16 = function () { const v = this.view.getUint16(this.pos); this.pos += 2; return v; };
  Reader.prototype.i32 = function () { const v = this.view.getInt32(this.pos); this.pos += 4; return v; };
  Reader.prototype.f32 = function () { const v = this.view.getFloat32(this.pos); this.pos += 4; return v; };
  Reader.prototype.f64 = function () { const v = this.view.getFloat64(this.pos); this.pos += 8; return v; };
  Reader.prototype.bytes = function (n) { const v = new Uint8Array(this.view.buffer, this.pos, n); this.pos += n; return v; };
  Reader.prototype.varLong = function () {
    let shift = 0n;
    let result = 0n;
    while (shift < 64n) {
      const part = BigInt(this.u8());
      result |= (part & 0x7fn) << shift;
      if ((part & 0x80n) === 0n) {
        const value = (result >> 1n) ^ -(result & 1n);
        return Number(value);
      }
      shift += 7n;
    }
    throw new Error("malformed varint");
  };

  function readValue(reader, strings) {
    const tag = reader.u8();
    switch (tag) {
      case 0: return null;
      case 1: return false;
      case 2: return true;
      case 3: return reader.varLong();
      case 4: return reader.f32();
      case 5: return reader.f64();
      case 6: return strings[reader.varLong()];
      case 7: {
        const size = reader.varLong();
        const array = [];
        for (let i = 0; i < size; i++) array.push(readValue(reader, strings));
        return array;
      }
      case 8: {
        const size = reader.varLong();
        const object = {};
        for (let i = 0; i < size; i++) {
          const key = strings[reader.varLong()];
          object[key] = readValue(reader, strings);
        }
        return object;
      }
      default: throw new Error("unknown tag " + tag);
    }
  }

  function decode(buffer) {
    const reader = new Reader(buffer);
    const magic = String.fromCharCode.apply(null, reader.bytes(MAGIC.length));
    if (magic !== MAGIC) throw new Error("not a .smevfx file");
    const version = reader.u8();
    const sections = reader.u16();
    let strings = [];
    let root = null;
    const textures = {};
    for (let i = 0; i < sections; i++) {
      const tag = reader.u8();
      const length = reader.i32();
      const start = reader.pos;
      if (tag === 1) {
        const inner = new Reader(buffer);
        inner.pos = start;
        const count = inner.varLong();
        strings = [];
        for (let k = 0; k < count; k++) {
          const size = inner.varLong();
          strings.push(new TextDecoder("utf-8").decode(new Uint8Array(buffer, inner.pos, size)));
          inner.pos += size;
        }
      } else if (tag === 2) {
        const inner = new Reader(buffer);
        inner.pos = start;
        root = readValue(inner, strings);
      } else if (tag === 3) {
        const inner = new Reader(buffer);
        inner.pos = start;
        const size = inner.varLong();
        const name = new TextDecoder("utf-8").decode(new Uint8Array(buffer, inner.pos, size));
        inner.pos += size;
        textures[name] = buffer.slice(inner.pos, start + length);
      }
      reader.pos = start + length;
    }
    return { version: version, root: root, textures: textures };
  }

  global.SmeVfx = { decode: decode };
})(window);
