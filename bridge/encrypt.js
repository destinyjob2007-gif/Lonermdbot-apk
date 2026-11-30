// node encrypt.js <in.zip> <out.bin> <64-hex-key>   (AES-256-CTR, 16-byte IV in front)
const fs = require('fs'), crypto = require('crypto');
const [inp, out, hex] = process.argv.slice(2);
if (!inp || !out || !/^[0-9a-f]{64}$/.test(hex || '')) { console.error('usage: encrypt.js in out key64hex'); process.exit(2); }
const iv = crypto.randomBytes(16);
const c = crypto.createCipheriv('aes-256-ctr', Buffer.from(hex, 'hex'), iv);
const ws = fs.createWriteStream(out); ws.write(iv);
fs.createReadStream(inp).pipe(c).pipe(ws).on('finish', () => console.log('encrypted', fs.statSync(out).size, 'bytes'));
