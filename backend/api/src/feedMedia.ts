/** Inspect container metadata without decoding frames or trusting a client duration. */
function feedMediaInfo(bytes: Buffer) {
  let result = 0;
  let video = false, audio = false;
  let boxes = 0;
  function scan(start: number, end: number, depth: number) {
    if (depth > 4) throw Error('Invalid media container');
    for (let at = start; at + 8 <= end;) {
      if (++boxes > 10_000) throw Error('Invalid media container');
      let size = bytes.readUInt32BE(at);
      const name = bytes.toString('ascii', at + 4, at + 8);
      let header = 8;
      if (size === 1) {
        if (at + 16 > end) throw Error('Invalid media container');
        const wide = bytes.readBigUInt64BE(at + 8);
        if (wide > BigInt(Number.MAX_SAFE_INTEGER)) throw Error('Invalid media container');
        size = Number(wide); header = 16;
      } else if (size === 0) size = end - at;
      if (size < header || at + size > end) throw Error('Invalid media container');
      const payload = at + header;
      if (name === 'mvhd' || name === 'mdhd') {
        const v = bytes[payload], offset = v === 1 ? 20 : 12;
        if (v > 1 || payload + offset + (v === 1 ? 12 : 8) > at + size) throw Error('Invalid media duration');
        const scale = bytes.readUInt32BE(payload + offset);
        const ticks = v === 1 ? Number(bytes.readBigUInt64BE(payload + offset + 4)) : bytes.readUInt32BE(payload + offset + 4);
        if (scale && Number.isSafeInteger(ticks)) result = Math.max(result, ticks * 1000 / scale);
      } else if (name === 'hdlr') {
        if(payload + 12 > at + size)throw Error('Invalid media container');
        const handler=bytes.toString('ascii',payload+8,payload+12);video ||= handler==='vide';audio ||= handler==='soun';
      } else if (['moov','trak','mdia'].includes(name)) scan(payload, at + size, depth + 1);
      at += size;
    }
  }
  scan(0, bytes.length, 0);
  if (!Number.isFinite(result) || result <= 0) throw Error('Invalid media duration');
  return {durationMs:Math.ceil(result),video,audio};
}
export function feedMediaDuration(bytes:Buffer) {return feedMediaInfo(bytes).durationMs;}

export function validateFeedMedia(bytes: Buffer, contentType: string) {
  const mime = contentType.toLowerCase().split(';')[0].trim();
  if (!Buffer.isBuffer(bytes) || !bytes.length || bytes.length > 8 * 1024 * 1024) throw Error('Media size exceeds limit');
  if (mime.startsWith('image/')) {
    const valid = (mime === 'image/jpeg' && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) ||
      (mime === 'image/png' && bytes.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]))) ||
      (mime === 'image/webp' && bytes.toString('ascii',0,4) === 'RIFF' && bytes.toString('ascii',8,12) === 'WEBP');
    if (!valid || bytes.length > 8 * 1024 * 1024) throw Error('Invalid image');
    return {type:'image',contentType:mime,durationMs:0};
  }
  if (!['video/mp4','audio/mp4'].includes(mime)) throw Error('Unsupported media');
  const info=feedMediaInfo(bytes),durationMs=info.durationMs;
  if(mime==='video/mp4'?!info.video:!info.audio||info.video)throw Error('Unsupported media');
  // AAC container padding does not represent extra recorded seconds.
  if (durationMs > (mime === 'video/mp4' ? 15_250 : 30_250)) throw Error(mime === 'video/mp4' ? 'Video must be 15 seconds or shorter' : 'Audio must be 30 seconds or shorter');
  return {type:mime === 'video/mp4' ? 'video':'voice',contentType:mime,durationMs};
}
