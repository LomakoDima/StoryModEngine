(function (global) {
  function hash(seed) {
    let x = Math.sin(seed * 12.9898) * 43758.5453;
    return x - Math.floor(x);
  }

  function Rng(seed) {
    this.state = seed >>> 0 || 1;
  }
  Rng.prototype.next = function () {
    this.state ^= this.state << 13;
    this.state ^= this.state >>> 17;
    this.state ^= this.state << 5;
    this.state >>>= 0;
    return this.state / 4294967296;
  };
  Rng.prototype.range = function (a, b) { return a + (b - a) * this.next(); };

  const EXPR_CACHE = {};
  const EXPR_STATE = { time: 0, progress: 0 };

  function exprHash(x, y, z) {
    let n = (x * 374761393 + y * 668265263 + z * 1274126177) | 0;
    n = Math.imul(n ^ (n >>> 13), 1274126177);
    n = n ^ (n >>> 16);
    return (n >>> 0) / 4294967295;
  }

  function exprNoise(x, y, z) {
    x = x || 0; y = y || 0; z = z || 0;
    const xi = Math.floor(x), yi = Math.floor(y), zi = Math.floor(z);
    const fx = x - xi, fy = y - yi, fz = z - zi;
    const sx = fx * fx * (3 - 2 * fx);
    const sy = fy * fy * (3 - 2 * fy);
    const sz = fz * fz * (3 - 2 * fz);
    const c00 = exprHash(xi, yi, zi) + (exprHash(xi + 1, yi, zi) - exprHash(xi, yi, zi)) * sx;
    const c10 = exprHash(xi, yi + 1, zi) + (exprHash(xi + 1, yi + 1, zi) - exprHash(xi, yi + 1, zi)) * sx;
    const c01 = exprHash(xi, yi, zi + 1) + (exprHash(xi + 1, yi, zi + 1) - exprHash(xi, yi, zi + 1)) * sx;
    const c11 = exprHash(xi, yi + 1, zi + 1) + (exprHash(xi + 1, yi + 1, zi + 1) - exprHash(xi, yi + 1, zi + 1)) * sx;
    const a0 = c00 + (c10 - c00) * sy;
    const a1 = c01 + (c11 - c01) * sy;
    return a0 + (a1 - a0) * sz;
  }

  function exprStep(edge, x) { return x >= edge ? 1 : 0; }
  function exprClamp(v, lo, hi) { return Math.min(Math.max(v, Math.min(lo, hi)), Math.max(lo, hi)); }
  function exprLerp(a, b, t) { return a + (b - a) * t; }

  function evaluate(value, params, rng, fallback) {
    if (value === undefined || value === null) return fallback;
    if (typeof value === "number") return value;
    if (typeof value === "boolean") return value ? 1 : 0;
    if (Array.isArray(value)) {
      if (value.length === 2 && typeof value[0] === "number") return rng.range(value[0], value[1]);
      return fallback;
    }
    if (typeof value === "object") {
      if (value.value !== undefined) {
        let v = evaluate(value.value, params, rng, fallback);
        if (value.mul !== undefined) {
          const m = typeof value.mul === "string" ? params[value.mul] : value.mul;
          if (typeof m === "number") v *= m;
        }
        if (value.add !== undefined) {
          const a = typeof value.add === "string" ? params[value.add] : value.add;
          if (typeof a === "number") v += a;
        }
        if (value.min !== undefined) v = Math.max(v, evaluate(value.min, params, rng, v));
        if (value.max !== undefined) v = Math.min(v, evaluate(value.max, params, rng, v));
        return v;
      }
      if (value.min !== undefined && value.max !== undefined) {
        return rng.range(evaluate(value.min, params, rng, 0), evaluate(value.max, params, rng, 1));
      }
      return fallback;
    }
    if (typeof value === "string") {
      if (value.startsWith("$")) {
        const raw = params[value.slice(1)];
        return typeof raw === "number" ? raw : fallback;
      }
      if (value.startsWith("=")) {
        let expression = value.slice(1);
        expression = expression.replace(/\$([a-zA-Z_][\w]*)/g, function (_, name) {
          const raw = params[name];
          return typeof raw === "number" ? String(raw) : "0";
        });
        try {
          let fn = EXPR_CACHE[expression];
          if (!fn) {
            fn = Function(
              "t", "time", "progress", "rand", "random", "noise", "step", "clamp", "lerp",
              "sin", "cos", "abs", "min", "max", "floor", "sqrt", "pow", "PI",
              '"use strict";return (' + expression + ")");
            EXPR_CACHE[expression] = fn;
          }
          const v = fn(
            EXPR_STATE.time, EXPR_STATE.time, EXPR_STATE.progress,
            Math.random(), Math.random(), exprNoise, exprStep, exprClamp, exprLerp,
            Math.sin, Math.cos, Math.abs, Math.min, Math.max, Math.floor, Math.sqrt, Math.pow, Math.PI);
          return typeof v === "number" && isFinite(v) ? v : fallback;
        } catch (e) {
          return fallback;
        }
      }
      const parsed = parseFloat(value);
      return isNaN(parsed) ? fallback : parsed;
    }
    return fallback;
  }

  function parseColor(value, params, fallback) {
    let raw = value;
    if (typeof raw === "string" && raw.startsWith("$")) raw = params[raw.slice(1)];
    if (typeof raw !== "string") return fallback;
    const hex = raw.replace("#", "");
    if (hex.length < 6) return fallback;
    return [
      parseInt(hex.slice(0, 2), 16) / 255,
      parseInt(hex.slice(2, 4), 16) / 255,
      parseInt(hex.slice(4, 6), 16) / 255,
    ];
  }

  function sampleCurve(curve, t) {
    if (!curve || !curve.length) return 1;
    if (t <= curve[0][0]) return curve[0][1];
    for (let i = 1; i < curve.length; i++) {
      if (t <= curve[i][0]) {
        const a = curve[i - 1];
        const b = curve[i];
        const span = Math.max(1e-5, b[0] - a[0]);
        const f = (t - a[0]) / span;
        return a[1] + (b[1] - a[1]) * f;
      }
    }
    return curve[curve.length - 1][1];
  }

  function sampleGradient(gradient, t) {
    if (!gradient || !gradient.length) return null;
    if (t <= gradient[0][0]) return hexToRgb(gradient[0][1]);
    for (let i = 1; i < gradient.length; i++) {
      if (t <= gradient[i][0]) {
        const a = gradient[i - 1];
        const b = gradient[i];
        const span = Math.max(1e-5, b[0] - a[0]);
        const f = (t - a[0]) / span;
        const ca = hexToRgb(a[1]);
        const cb = hexToRgb(b[1]);
        return [ca[0] + (cb[0] - ca[0]) * f, ca[1] + (cb[1] - ca[1]) * f, ca[2] + (cb[2] - ca[2]) * f];
      }
    }
    return hexToRgb(gradient[gradient.length - 1][1]);
  }

  function hexToRgb(raw) {
    const hex = String(raw).replace("#", "");
    return [
      parseInt(hex.slice(0, 2), 16) / 255,
      parseInt(hex.slice(2, 4), 16) / 255,
      parseInt(hex.slice(4, 6), 16) / 255,
    ];
  }

  function sampleShape(shape, rng, out) {
    const type = (shape && shape.type) || "point";
    const offset = (shape && shape.offset) || [0, 0, 0];
    let x = 0;
    let y = 0;
    let z = 0;
    let dx = 0;
    let dy = 1;
    let dz = 0;
    const radius = shape ? numberOf(shape.radius, 1) : 0;
    if (type === "sphere" || type === "hemisphere") {
      const theta = rng.next() * Math.PI * 2;
      const phi = Math.acos(2 * rng.next() - 1);
      const r = shape.surface ? radius : radius * Math.cbrt(rng.next());
      dx = Math.sin(phi) * Math.cos(theta);
      dy = type === "hemisphere" ? Math.abs(Math.cos(phi)) : Math.cos(phi);
      dz = Math.sin(phi) * Math.sin(theta);
      x = dx * r; y = dy * r; z = dz * r;
    } else if (type === "circle" || type === "sector") {
      const theta = rng.next() * Math.PI * 2;
      const r = shape.surface ? radius : radius * Math.sqrt(rng.next());
      x = Math.cos(theta) * r;
      z = Math.sin(theta) * r;
      dx = Math.cos(theta); dy = 0; dz = Math.sin(theta);
    } else if (type === "box" || type === "box_edges" || type === "box_corners") {
      const size = shape.size || [1, 1, 1];
      x = (rng.next() - 0.5) * numberOf(size[0], 1);
      y = (rng.next() - 0.5) * numberOf(size[1], 1);
      z = (rng.next() - 0.5) * numberOf(size[2], 1);
      const len = Math.hypot(x, y, z) || 1;
      dx = x / len; dy = y / len; dz = z / len;
    } else if (type === "cone") {
      const angle = (shape.angle || 25) * Math.PI / 180;
      const theta = rng.next() * Math.PI * 2;
      const spread = Math.tan(angle) * rng.next();
      dx = Math.cos(theta) * spread;
      dz = Math.sin(theta) * spread;
      dy = 1;
      const len = Math.hypot(dx, dy, dz) || 1;
      dx /= len; dy /= len; dz /= len;
      const r = radius * Math.sqrt(rng.next());
      x = Math.cos(theta) * r;
      z = Math.sin(theta) * r;
    } else if (type === "points" && shape.points && shape.points.length >= 3) {
      const count = Math.floor(shape.points.length / 3);
      const index = Math.floor(rng.next() * count) * 3;
      const scale = numberOf(shape.radius, 1) || 1;
      const jitter = shape.inner_radius || 0;
      x = shape.points[index] * scale + (rng.next() * 2 - 1) * jitter;
      y = shape.points[index + 1] * scale + (rng.next() * 2 - 1) * jitter;
      z = shape.points[index + 2] * scale + (rng.next() * 2 - 1) * jitter;
      const len = Math.hypot(x, y, z) || 1;
      dx = x / len; dy = y / len; dz = z / len;
    }
    out[0] = x + numberOf(offset[0], 0);
    out[1] = y + numberOf(offset[1], 0);
    out[2] = z + numberOf(offset[2], 0);
    out[3] = dx; out[4] = dy; out[5] = dz;
  }

  function numberOf(value, fallback) {
    if (typeof value === "number") return value;
    if (Array.isArray(value) && value.length === 2) return (value[0] + value[1]) / 2;
    return fallback;
  }

  function Emitter(def, effect, index) {
    this.def = def;
    this.effect = effect;
    this.index = index;
    this.name = def.name || ("emitter" + index);
    this.delay = def.delay || 0;
    this.duration = def.duration === undefined ? 1 : def.duration;
    this.loop = !!def.loop;
    this.max = def.max || 500;
    this.particles = [];
    this.carry = 0;
    this.bursts = [];
    this.time = -this.delay;
    const spawn = def.spawn || {};
    const list = spawn.bursts || [];
    for (const burst of list) {
      const cycles = Math.max(1, Math.min(64, burst.cycles || 1));
      for (let c = 0; c < cycles; c++) {
        this.bursts.push({ time: (burst.time || 0) + (burst.interval || 0) * c, count: burst.count, fired: false });
      }
    }
    if (spawn.burst !== undefined) this.bursts.push({ time: 0, count: spawn.burst, fired: false });
    this.lastCycle = 0;
  }

  function Effect(root, params, seed) {
    this.root = root;
    this.params = Object.assign({}, root.parameters || {}, params || {});
    this.rng = new Rng(seed || 1337);
    this.emitters = (root.emitters || []).map((def, index) => new Emitter(def, this, index));
    this.byName = {};
    for (const emitter of this.emitters) this.byName[emitter.name] = emitter;
    this.events = root.events || [];
    this.time = 0;
    this.spawned = 0;
  }

  Effect.prototype.reset = function (seed) {
    for (const emitter of this.emitters) {
      emitter.particles.length = 0;
      emitter.carry = 0;
      emitter.time = -emitter.delay;
      for (const burst of emitter.bursts) burst.fired = false;
      emitter.lastCycle = 0;
    }
    this.time = 0;
    this.spawned = 0;
    this.rng = new Rng(seed || 1337);
  };

  Effect.prototype.step = function (dt) {
    this.time += dt;
    for (const emitter of this.emitters) this.stepEmitter(emitter, dt);
  };

  Effect.prototype.stepEmitter = function (emitter, dt) {
    const previous = emitter.time;
    emitter.time += dt;
    EXPR_STATE.time = emitter.time;
    EXPR_STATE.progress = emitter.duration > 0 ? Math.min(1, Math.max(0, emitter.time / emitter.duration)) : 0;
    const def = emitter.def;
    const spawn = def.spawn || {};
    if (emitter.time >= 0) {
      const within = emitter.loop || emitter.time <= emitter.duration;
      if (within) {
        const rate = evaluate(spawn.rate, this.params, this.rng, 0);
        if (rate > 0) {
          emitter.carry += rate * dt;
          const count = Math.floor(emitter.carry);
          emitter.carry -= count;
          for (let i = 0; i < count; i++) this.spawnOne(emitter, null, 0, 0, 0);
        }
      }
      const looping = emitter.loop && emitter.duration > 0;
      const cycle = looping ? emitter.time % emitter.duration : emitter.time;
      if (looping && cycle < emitter.lastCycle) {
        for (const burst of emitter.bursts) burst.fired = false;
      }
      emitter.lastCycle = cycle;
      for (const burst of emitter.bursts) {
        if (!burst.fired && cycle >= burst.time) {
          burst.fired = true;
          const amount = Math.round(evaluate(burst.count, this.params, this.rng, 1));
          for (let i = 0; i < amount; i++) this.spawnOne(emitter, null, 0, 0, 0);
        }
      }
    }
    const list = emitter.particles;
    const modules = def.modules || [];
    for (let i = list.length - 1; i >= 0; i--) {
      const p = list[i];
      p.age += dt;
      if (p.age >= p.life) {
        this.fireEvents(emitter, p, "death");
        list.splice(i, 1);
        continue;
      }
      const t = p.age / p.life;
      for (const module of modules) {
        this.applyModule(module, emitter, p, dt, t);
      }
      this.shadeParticle(emitter, p, dt);
      p.px = p.x; p.py = p.y; p.pz = p.z;
      p.x += p.vx * dt;
      p.y += p.vy * dt;
      p.z += p.vz * dt;
    }
  };

  function vnoise(x, y, z) {
    const xi = Math.floor(x), yi = Math.floor(y), zi = Math.floor(z);
    const xf = x - xi, yf = y - yi, zf = z - zi;
    const sx = xf * xf * xf * (xf * (xf * 6 - 15) + 10);
    const sy = yf * yf * yf * (yf * (yf * 6 - 15) + 10);
    const sz = zf * zf * zf * (zf * (zf * 6 - 15) + 10);
    function h(a, b, c) {
      let n = (a * 374761393 + b * 668265263 + c * 1274126177) | 0;
      n = Math.imul(n ^ (n >>> 13), 1274126177);
      n = n ^ (n >>> 16);
      return (n >>> 0) / 4294967295;
    }
    const c00 = h(xi, yi, zi) + (h(xi + 1, yi, zi) - h(xi, yi, zi)) * sx;
    const c10 = h(xi, yi + 1, zi) + (h(xi + 1, yi + 1, zi) - h(xi, yi + 1, zi)) * sx;
    const c01 = h(xi, yi, zi + 1) + (h(xi + 1, yi, zi + 1) - h(xi, yi, zi + 1)) * sx;
    const c11 = h(xi, yi + 1, zi + 1) + (h(xi + 1, yi + 1, zi + 1) - h(xi, yi + 1, zi + 1)) * sx;
    const a0 = c00 + (c10 - c00) * sy;
    const a1 = c01 + (c11 - c01) * sy;
    return a0 + (a1 - a0) * sz;
  }

  function potential(x, y, z, offset, frequency, octaves) {
    let total = 0, amp = 1, norm = 0, freq = frequency;
    for (let o = 0; o < octaves; o++) {
      total += vnoise(x * freq + offset, y * freq, z * freq + o * 23.1) * amp;
      norm += amp;
      amp *= 0.5;
      freq *= 2.09;
    }
    return total / norm;
  }

  Effect.prototype.cloudOf = function (emitter) {
    if (emitter.cloudTime === this.time) return emitter.cloud;
    const list = emitter.particles;
    const cloud = { x: 0, y: 0, z: 0, spread: 0.05 };
    if (list.length) {
      for (const q of list) { cloud.x += q.x; cloud.y += q.y; cloud.z += q.z; }
      cloud.x /= list.length; cloud.y /= list.length; cloud.z /= list.length;
      let far = 0;
      for (const q of list) {
        const dx = q.x - cloud.x, dy = q.y - cloud.y, dz = q.z - cloud.z;
        const d2 = dx * dx + dy * dy + dz * dz;
        if (d2 > far) far = d2;
      }
      cloud.spread = Math.max(0.05, Math.sqrt(far));
    }
    emitter.cloud = cloud;
    emitter.cloudTime = this.time;
    return cloud;
  };

  Effect.prototype.shadeParticle = function (emitter, p, dt) {
    const modules = emitter.def.modules || [];
    let def = null;
    for (const module of modules) if (module.type === "smoke_shading") def = module;
    if (!def) { p.shade = 1; return; }
    const cloud = this.cloudOf(emitter);
    const ambient = def.ambient === undefined ? 0.35 : def.ambient;
    const rim = def.rim === undefined ? 0.5 : def.rim;
    const sun = def.sun === undefined ? 0.45 : def.sun;
    const response = def.response === undefined ? 6 : def.response;
    let lx = 0, ly = 1, lz = 0;
    if (def.light && def.light.length >= 3) { lx = numberOf(def.light[0], 0); ly = numberOf(def.light[1], 1); lz = numberOf(def.light[2], 0); }
    const ll = Math.sqrt(lx * lx + ly * ly + lz * lz) || 1;
    lx /= ll; ly /= ll; lz /= ll;
    const authored = def.radius ? evaluate(def.radius, this.params, this.rng, 0) : 0;
    const spread = authored > 0 ? authored : cloud.spread;
    const dx = p.x - cloud.x, dy = p.y - cloud.y, dz = p.z - cloud.z;
    const dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
    const depth = Math.min(1, dist / spread);
    const facing = dist > 1e-4 ? (dx * lx + dy * ly + dz * lz) / dist : 0;
    const target = ambient + rim * depth * depth + sun * Math.max(0, facing) * (0.35 + 0.65 * depth);
    const blend = 1 - Math.exp(-response * dt);
    if (p.shade === undefined) p.shade = target;
    p.shade += (target - p.shade) * blend;
  };

  Effect.prototype.applyModule = function (module, emitter, p, dt, t) {
    switch (module.type) {
      case "gravity":
        p.vy -= evaluate(module.strength, this.params, this.rng, 9.8) * dt;
        break;
      case "drag": {
        const k = Math.exp(-evaluate(module.amount, this.params, this.rng, 1) * dt);
        p.vx *= k; p.vy *= k; p.vz *= k;
        break;
      }
      case "acceleration": {
        const v = module.value || [0, 1, 0];
        p.vx += numberOf(v[0], 0) * dt;
        p.vy += numberOf(v[1], 0) * dt;
        p.vz += numberOf(v[2], 0) * dt;
        break;
      }
      case "curl_noise": {
        const strength = evaluate(module.strength, this.params, this.rng, 1) * dt;
        const frequency = module.frequency === undefined ? 0.4 : module.frequency;
        const octaves = module.octaves === undefined ? 2 : module.octaves;
        const shift = this.time * (module.speed === undefined ? 0.3 : module.speed);
        const e = 0.35;
        const px = p.x, py = p.y + shift, pz = p.z;
        const dy1 = potential(px, py + e, pz, 0, frequency, octaves) - potential(px, py - e, pz, 0, frequency, octaves);
        const dz1 = potential(px, py, pz + e, 71, frequency, octaves) - potential(px, py, pz - e, 71, frequency, octaves);
        const dx1 = potential(px + e, py, pz, 137, frequency, octaves) - potential(px - e, py, pz, 137, frequency, octaves);
        const scale = strength / (2 * e);
        p.vx += (dy1 - dz1) * scale;
        p.vy += (dz1 - dx1) * scale;
        p.vz += (dx1 - dy1) * scale;
        break;
      }
      case "noise": {
        const strength = evaluate(module.strength, this.params, this.rng, 1);
        const speed = module.speed || 0.6;
        const phase = p.seed * 6.28 + this.time * speed;
        p.vx += Math.sin(phase * 1.7) * strength * dt;
        p.vy += Math.sin(phase * 1.1 + 2.0) * strength * dt * 0.5;
        p.vz += Math.cos(phase * 1.3) * strength * dt;
        break;
      }
      case "rotation":
        p.spin += evaluate(module.speed, this.params, this.rng, 0) * dt * (p.spinDir || 1);
        break;
      case "sub_emitter": {
        const child = this.byName[module.emitter];
        if (!child) break;
        const rate = evaluate(module.rate, this.params, this.rng, 0);
        const spacing = module.spacing || 0;
        let wanted = 0;
        if (spacing > 0) {
          const moved = Math.hypot(p.x - p.lastX, p.y - p.lastY, p.z - p.lastZ);
          if (moved >= spacing) {
            wanted = 1;
            p.lastX = p.x; p.lastY = p.y; p.lastZ = p.z;
          }
        } else if (rate > 0) {
          p.carry = (p.carry || 0) + rate * dt;
          wanted = Math.floor(p.carry);
          p.carry -= wanted;
        }
        const inherit = module.inherit || 0;
        for (let i = 0; i < Math.min(wanted, 4); i++) {
          this.spawnOne(child, [p.x, p.y, p.z], p.vx * inherit, p.vy * inherit, p.vz * inherit);
        }
        break;
      }
      default:
        break;
    }
  };

  Effect.prototype.fireEvents = function (emitter, p, trigger) {
    for (const event of this.events) {
      if (event.emitter !== emitter.name) continue;
      if ((event.on || "death") !== trigger) continue;
      const target = this.byName[event.spawn];
      if (!target) continue;
      const amount = Math.round(evaluate(event.count, this.params, this.rng, 1));
      const inherit = event.inherit_velocity || 0;
      for (let i = 0; i < amount; i++) {
        this.spawnOne(target, [p.x, p.y, p.z], p.vx * inherit, p.vy * inherit, p.vz * inherit);
      }
    }
  };

  Effect.prototype.spawnOne = function (emitter, at, ivx, ivy, ivz) {
    if (emitter.particles.length >= emitter.max) return;
    const def = emitter.def;
    const init = def.init || {};
    const rng = this.rng;
    const sample = [0, 0, 0, 0, 1, 0];
    sampleShape(def.shape, rng, sample);
    const velocity = init.velocity || {};
    let dx = sample[3];
    let dy = sample[4];
    let dz = sample[5];
    const direction = velocity.direction;
    if (direction === "up") { dx = 0; dy = 1; dz = 0; }
    else if (direction === "random") {
      const theta = rng.next() * Math.PI * 2;
      const phi = Math.acos(2 * rng.next() - 1);
      dx = Math.sin(phi) * Math.cos(theta);
      dy = Math.cos(phi);
      dz = Math.sin(phi) * Math.sin(theta);
    } else if (Array.isArray(direction)) {
      const len = Math.hypot(direction[0], direction[1], direction[2]) || 1;
      dx = direction[0] / len; dy = direction[1] / len; dz = direction[2] / len;
    }
    const cone = (velocity.cone || 0) * Math.PI / 180;
    if (cone > 0) {
      const theta = rng.next() * Math.PI * 2;
      const spread = Math.tan(cone) * rng.next();
      dx += Math.cos(theta) * spread;
      dz += Math.sin(theta) * spread;
      const len = Math.hypot(dx, dy, dz) || 1;
      dx /= len; dy /= len; dz /= len;
    }
    const speed = evaluate(velocity.speed, this.params, rng, 0);
    const color = parseColor(init.color, this.params, [1, 1, 1]);
    const particle = {
      x: (at ? at[0] : 0) + sample[0],
      y: (at ? at[1] : 0) + sample[1],
      z: (at ? at[2] : 0) + sample[2],
      vx: dx * speed + ivx,
      vy: dy * speed + ivy,
      vz: dz * speed + ivz,
      age: 0,
      life: Math.max(0.05, evaluate(init.lifetime, this.params, rng, 1)),
      size: Math.max(0.001, evaluate(init.size, this.params, rng, 0.25)),
      alpha: evaluate(init.alpha, this.params, rng, 1),
      r: color[0], g: color[1], b: color[2],
      seed: rng.next(),
      spin: 0,
      spinDir: rng.next() < 0.5 ? -1 : 1,
      carry: 0,
    };
    particle.px = particle.x; particle.py = particle.y; particle.pz = particle.z;
    particle.lastX = particle.x; particle.lastY = particle.y; particle.lastZ = particle.z;
    emitter.particles.push(particle);
    this.spawned++;
  };

  Effect.prototype.appearance = function (emitter, p) {
    const modules = emitter.def.modules || [];
    const t = Math.min(1, p.age / p.life);
    let size = p.size;
    let alpha = p.alpha;
    let r = p.r;
    let g = p.g;
    let b = p.b;
    for (const module of modules) {
      if (module.type === "size_over_life") size *= sampleCurve(module.curve, t);
      else if (module.type === "alpha_over_life") alpha *= sampleCurve(module.curve, t);
      else if (module.type === "color_over_life") {
        const c = sampleGradient(module.gradient, t);
        if (c) { r = c[0]; g = c[1]; b = c[2]; }
      }
    }
    const shade = p.shade === undefined ? 1 : p.shade;
    return { size: size, alpha: alpha, r: r * shade, g: g * shade, b: b * shade };
  };

  global.VfxSim = {
    Effect: Effect,
    evaluate: evaluate,
    sampleCurve: sampleCurve,
  };
})(window);
