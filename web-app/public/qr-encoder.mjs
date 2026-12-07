/**
 * Pure ES Module ISO/IEC 18004 QR Code Encoder (Byte Mode, Error Correction Level M, Versions 1..11).
 * Zero external dependencies — produces standard camera-scannable QR matrices for Web & SVG/PNG rendering.
 */

const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);

(() => {
  let x = 1;
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x;
    GF_LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) {
    GF_EXP[i] = GF_EXP[i - 255];
  }
})();

function gfMul(a, b) {
  if (a === 0 || b === 0) return 0;
  return GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGeneratorPoly(degree) {
  let poly = new Uint8Array([1]);
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1);
    const factor = GF_EXP[i];
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j];
      next[j + 1] ^= gfMul(poly[j], factor);
    }
    poly = next;
  }
  return poly;
}

function rsComputeEcc(dataBytes, ecLen) {
  const gen = rsGeneratorPoly(ecLen);
  const res = new Uint8Array(ecLen);
  for (let i = 0; i < dataBytes.length; i++) {
    const factor = dataBytes[i] ^ res[0];
    res.copyWithin(0, 1);
    res[ecLen - 1] = 0;
    if (factor !== 0) {
      for (let j = 0; j < ecLen; j++) {
        res[j] ^= gfMul(gen[j + 1], factor);
      }
    }
  }
  return res;
}

// Error Correction Level M parameters for QR Versions 1..11 (ISO/IEC 18004 Table 9)
// Each entry: { version, totalCodewords, ecPerBlock, blocks: [[count, dataPerBlock], ...], align: [...] }
const QR_SPEC_M = [
  null,
  { version: 1, total: 26, ecPerBlock: 10, blocks: [[1, 16]], align: [] },
  { version: 2, total: 44, ecPerBlock: 16, blocks: [[1, 28]], align: [6, 18] },
  { version: 3, total: 70, ecPerBlock: 26, blocks: [[1, 44]], align: [6, 22] },
  { version: 4, total: 100, ecPerBlock: 18, blocks: [[2, 32]], align: [6, 26] },
  { version: 5, total: 134, ecPerBlock: 24, blocks: [[2, 43]], align: [6, 30] },
  { version: 6, total: 172, ecPerBlock: 16, blocks: [[4, 27]], align: [6, 34] },
  { version: 7, total: 196, ecPerBlock: 18, blocks: [[4, 31]], align: [6, 22, 38] },
  { version: 8, total: 242, ecPerBlock: 22, blocks: [[2, 38], [2, 39]], align: [6, 24, 42] },
  { version: 9, total: 292, ecPerBlock: 22, blocks: [[3, 36], [2, 37]], align: [6, 26, 46] },
  { version: 10, total: 346, ecPerBlock: 26, blocks: [[4, 43], [1, 44]], align: [6, 28, 50] },
  { version: 11, total: 404, ecPerBlock: 30, blocks: [[1, 50], [4, 51]], align: [6, 30, 54] }
];

function encodeUtf8Bytes(text) {
  if (typeof TextEncoder !== "undefined") {
    return new TextEncoder().encode(text);
  }
  const bytes = [];
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i);
    if (code < 0x80) bytes.push(code);
    else if (code < 0x800) bytes.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
    else bytes.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
  }
  return new Uint8Array(bytes);
}

function getDataCodewordCount(spec) {
  return spec.blocks.reduce((sum, [cnt, d]) => sum + cnt * d, 0);
}

function pickSpecForPayload(byteLen) {
  for (let v = 1; v < QR_SPEC_M.length; v++) {
    const spec = QR_SPEC_M[v];
    const dataCapBits = getDataCodewordCount(spec) * 8;
    const countBits = v >= 10 ? 16 : 8;
    const neededBits = 4 + countBits + byteLen * 8;
    if (neededBits <= dataCapBits) return spec;
  }
  return null;
}

function buildFinalCodewords(bytes, spec) {
  const dataCodewordsCount = getDataCodewordCount(spec);
  const countBits = spec.version >= 10 ? 16 : 8;
  const bits = [];
  const pushBits = (val, len) => {
    for (let i = len - 1; i >= 0; i--) {
      bits.push((val >>> i) & 1);
    }
  };

  // Mode indicator 0100 (Byte)
  pushBits(0b0100, 4);
  pushBits(bytes.length, countBits);
  for (let i = 0; i < bytes.length; i++) {
    pushBits(bytes[i], 8);
  }

  const totalDataBits = dataCodewordsCount * 8;
  const termLen = Math.min(4, totalDataBits - bits.length);
  for (let i = 0; i < termLen; i++) bits.push(0);
  while (bits.length % 8 !== 0) bits.push(0);

  const dataBytes = new Uint8Array(dataCodewordsCount);
  let byteIdx = 0;
  for (let i = 0; i < bits.length; i += 8) {
    let b = 0;
    for (let j = 0; j < 8; j++) b = (b << 1) | bits[i + j];
    dataBytes[byteIdx++] = b;
  }

  let padToggle = 0;
  while (byteIdx < dataCodewordsCount) {
    dataBytes[byteIdx++] = padToggle === 0 ? 0xec : 0x11;
    padToggle ^= 1;
  }

  // Split into RS blocks & compute ECC
  const dataBlocks = [];
  const ecBlocks = [];
  let offset = 0;
  for (const [count, dLen] of spec.blocks) {
    for (let i = 0; i < count; i++) {
      const slice = dataBytes.subarray(offset, offset + dLen);
      offset += dLen;
      dataBlocks.push(slice);
      ecBlocks.push(rsComputeEcc(slice, spec.ecPerBlock));
    }
  }

  const out = [];
  const maxDataLen = Math.max(...dataBlocks.map((b) => b.length));
  for (let i = 0; i < maxDataLen; i++) {
    for (const blk of dataBlocks) {
      if (i < blk.length) out.push(blk[i]);
    }
  }
  for (let i = 0; i < spec.ecPerBlock; i++) {
    for (const blk of ecBlocks) {
      if (i < blk.length) out.push(blk[i]);
    }
  }
  return new Uint8Array(out);
}

function computeFormatBits(maskPattern) {
  // EC Level M = 00
  const data = (0b00 << 3) | (maskPattern & 7);
  let rem = data << 10;
  const poly = 0x537;
  for (let i = 14; i >= 10; i--) {
    if ((rem >>> i) & 1) {
      rem ^= poly << (i - 10);
    }
  }
  return ((data << 10) | rem) ^ 0x5412;
}

function computeVersionBits(version) {
  let rem = version << 12;
  const poly = 0x1f25;
  for (let i = 17; i >= 12; i--) {
    if ((rem >>> i) & 1) {
      rem ^= poly << (i - 12);
    }
  }
  return (version << 12) | rem;
}

function setupFunctionModules(spec) {
  const n = spec.version * 4 + 17;
  const grid = Array.from({ length: n }, () => Array(n).fill(false));
  const isFunc = Array.from({ length: n }, () => Array(n).fill(false));

  const setFunc = (r, c, val) => {
    if (r < 0 || r >= n || c < 0 || c >= n) return;
    grid[r][c] = Boolean(val);
    isFunc[r][c] = true;
  };

  // Finder pattern + 1px separator
  const drawFinder = (r0, c0) => {
    for (let dr = -1; dr <= 7; dr++) {
      for (let dc = -1; dc <= 7; dc++) {
        const r = r0 + dr;
        const c = c0 + dc;
        if (r < 0 || r >= n || c < 0 || c >= n) continue;
        if (dr === -1 || dr === 7 || dc === -1 || dc === 7) {
          setFunc(r, c, false);
        } else {
          const dist = Math.max(Math.abs(dr - 3), Math.abs(dc - 3));
          setFunc(r, c, dist !== 2);
        }
      }
    }
  };

  drawFinder(0, 0);
  drawFinder(0, n - 7);
  drawFinder(n - 7, 0);

  // Alignment patterns
  const alignCoords = spec.align;
  for (const rCenter of alignCoords) {
    for (const cCenter of alignCoords) {
      const overlapsFinder =
        (rCenter <= 8 && cCenter <= 8) ||
        (rCenter <= 8 && cCenter >= n - 9) ||
        (rCenter >= n - 9 && cCenter <= 8);
      if (overlapsFinder) continue;
      for (let dr = -2; dr <= 2; dr++) {
        for (let dc = -2; dc <= 2; dc++) {
          const dist = Math.max(Math.abs(dr), Math.abs(dc));
          setFunc(rCenter + dr, cCenter + dc, dist !== 1);
        }
      }
    }
  }

  // Timing patterns
  for (let i = 8; i < n - 8; i++) {
    setFunc(6, i, i % 2 === 0);
    setFunc(i, 6, i % 2 === 0);
  }

  // Dark module
  setFunc(n - 8, 8, true);

  // Reserve format info cells
  for (let i = 0; i <= 8; i++) {
    if (i !== 6) {
      setFunc(8, i, false);
      setFunc(i, 8, false);
    }
  }
  for (let i = 0; i < 8; i++) {
    setFunc(8, n - 1 - i, false);
  }
  for (let i = 0; i < 7; i++) {
    setFunc(n - 1 - i, 8, false);
  }

  // Version information for V >= 7
  if (spec.version >= 7) {
    const vBits = computeVersionBits(spec.version);
    for (let i = 0; i < 18; i++) {
      const bit = Boolean((vBits >>> i) & 1);
      const a = Math.floor(i / 3);
      const b = n - 11 + (i % 3);
      setFunc(a, b, bit);
      setFunc(b, a, bit);
    }
  }

  return { n, grid, isFunc };
}

function drawFormatInfo(grid, n, maskPattern) {
  const fmt = computeFormatBits(maskPattern);
  // Copy 1: top-left around finder
  for (let i = 0; i <= 5; i++) grid[8][i] = Boolean((fmt >>> (14 - i)) & 1);
  grid[8][7] = Boolean((fmt >>> (14 - 6)) & 1);
  grid[8][8] = Boolean((fmt >>> (14 - 7)) & 1);
  grid[7][8] = Boolean((fmt >>> (14 - 8)) & 1);
  for (let i = 9; i < 15; i++) grid[14 - i][8] = Boolean((fmt >>> (14 - i)) & 1);

  // Copy 2: bottom-left & top-right
  for (let i = 0; i < 7; i++) grid[n - 1 - i][8] = Boolean((fmt >>> (14 - i)) & 1);
  for (let i = 7; i < 15; i++) grid[8][n - 15 + i] = Boolean((fmt >>> (14 - i)) & 1);
}

function maskCondition(maskPattern, r, c) {
  switch (maskPattern) {
    case 0:
      return (r + c) % 2 === 0;
    case 1:
      return r % 2 === 0;
    case 2:
      return c % 3 === 0;
    case 3:
      return (r + c) % 3 === 0;
    case 4:
      return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
    case 5:
      return ((r * c) % 2) + ((r * c) % 3) === 0;
    case 6:
      return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
    case 7:
      return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
    default:
      return false;
  }
}

function placeDataAndMask(baseGrid, isFunc, n, codewords, maskPattern) {
  const grid = baseGrid.map((row) => row.slice());
  let bitIndex = 0;
  const totalBits = codewords.length * 8;
  let dirUp = true;

  for (let col = n - 1; col >= 1; col -= 2) {
    if (col === 6) col -= 1; // Skip vertical timing column
    for (let step = 0; step < n; step++) {
      const r = dirUp ? n - 1 - step : step;
      for (let dc = 0; dc < 2; dc++) {
        const c = col - dc;
        if (isFunc[r][c]) continue;
        let bit = false;
        if (bitIndex < totalBits) {
          const byteVal = codewords[bitIndex >>> 3];
          bit = Boolean((byteVal >>> (7 - (bitIndex & 7))) & 1);
          bitIndex++;
        }
        grid[r][c] = maskCondition(maskPattern, r, c) ? !bit : bit;
      }
    }
    dirUp = !dirUp;
  }

  drawFormatInfo(grid, n, maskPattern);
  return grid;
}

function scorePenalty(grid) {
  const n = grid.length;
  let penalty = 0;

  // N1: 5+ consecutive same-color modules in row/col
  for (let r = 0; r < n; r++) {
    let runColor = grid[r][0];
    let runLen = 1;
    for (let c = 1; c < n; c++) {
      if (grid[r][c] === runColor) {
        runLen++;
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5);
        runColor = grid[r][c];
        runLen = 1;
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5);
  }

  for (let c = 0; c < n; c++) {
    let runColor = grid[0][c];
    let runLen = 1;
    for (let r = 1; r < n; r++) {
      if (grid[r][c] === runColor) {
        runLen++;
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5);
        runColor = grid[r][c];
        runLen = 1;
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5);
  }

  // N2: 2x2 blocks of same color
  for (let r = 0; r < n - 1; r++) {
    for (let c = 0; c < n - 1; c++) {
      const v = grid[r][c];
      if (grid[r][c + 1] === v && grid[r + 1][c] === v && grid[r + 1][c + 1] === v) {
        penalty += 3;
      }
    }
  }

  // N3: 1:1:3:1:1 finder-like ratio with 4 light modules on either side
  const matchesFinderRun = (line, idx) => {
    // pattern: [D, L, D, D, D, L, D] at idx..idx+6
    if (
      !(
        line[idx] &&
        !line[idx + 1] &&
        line[idx + 2] &&
        line[idx + 3] &&
        line[idx + 4] &&
        !line[idx + 5] &&
        line[idx + 6]
      )
    ) {
      return false;
    }
    const leftWhite =
      idx >= 4 && !line[idx - 1] && !line[idx - 2] && !line[idx - 3] && !line[idx - 4];
    const rightWhite =
      idx + 10 < line.length &&
      !line[idx + 7] &&
      !line[idx + 8] &&
      !line[idx + 9] &&
      !line[idx + 10];
    return leftWhite || rightWhite;
  };

  for (let r = 0; r < n; r++) {
    const row = grid[r];
    for (let c = 0; c <= n - 7; c++) {
      if (matchesFinderRun(row, c)) penalty += 40;
    }
  }
  const colBuf = Array(n);
  for (let c = 0; c < n; c++) {
    for (let r = 0; r < n; r++) colBuf[r] = grid[r][c];
    for (let r = 0; r <= n - 7; r++) {
      if (matchesFinderRun(colBuf, r)) penalty += 40;
    }
  }

  // N4: dark module balance around 50%
  let dark = 0;
  for (let r = 0; r < n; r++) {
    for (let c = 0; c < n; c++) {
      if (grid[r][c]) dark++;
    }
  }
  const pct = (dark * 100) / (n * n);
  const k = Math.floor(Math.abs(pct - 50) / 5);
  penalty += k * 10;

  return penalty;
}

/**
 * Generates an ISO/IEC 18004 standard QR matrix (boolean[][], true = dark module).
 */
export function encodeQrMatrix(payload = "") {
  const text = String(payload || "WFP-MACHINE").trim() || "WFP-MACHINE";
  let bytes = encodeUtf8Bytes(text);
  let spec = pickSpecForPayload(bytes.length);
  if (!spec) {
    // Truncate cleanly to Version 11-M capacity (251 bytes) if an oversized payload is passed
    bytes = bytes.subarray(0, 251);
    spec = QR_SPEC_M[11];
  }

  const codewords = buildFinalCodewords(bytes, spec);
  const { n, grid: baseGrid, isFunc } = setupFunctionModules(spec);

  let bestGrid = null;
  let bestScore = Infinity;
  for (let mask = 0; mask < 8; mask++) {
    const candidate = placeDataAndMask(baseGrid, isFunc, n, codewords, mask);
    const score = scorePenalty(candidate);
    if (score < bestScore) {
      bestScore = score;
      bestGrid = candidate;
    }
  }
  return bestGrid;
}
