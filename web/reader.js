const maxBytes = 10 * 1024 * 1024;
const library = new URL('./lib/', location.href).href;
const fail = message => { throw new Error(message); };
function canvasFor(w,h,desired) {
  if (w<1 || h<1 || !Number.isFinite(w+h)) fail('This page has invalid dimensions.');
  const scale = Math.min(desired, 2450/Math.max(w,h), Math.sqrt(3900000/(w*h)));
  const canvas=document.createElement('canvas');
  canvas.width=Math.max(1,Math.floor(w*scale));
  canvas.height=Math.max(1,Math.floor(h*scale));
  return {canvas,scale};
}
function lines(items) {
  let s='',last=null;
  for (const item of items) {
    if (!item.str?.trim()) continue;
    const y=item.transform[5];
    s += (last===null?'':Math.abs(last-y)>3?'\n':' ') + item.str.trim();
    last=y;
  }
  return s;
}
async function ocr(canvas,job) {
  if (!job.worker) {
    const pending = Tesseract.createWorker('eng',1,{
      workerPath:library+'worker.min.js', corePath:library+'tesseract-core-lstm.js',
      langPath:library, gzip:false, workerBlobURL:false, cacheMethod:'none',
      logger: m => { if(m.status==='recognizing text'&&!job.cancelled)job.stage('Reading scan · '+Math.round(100*m.progress)+'%'); }
    });
    pending.then(worker=>{if(job.cancelled)worker.terminate();},()=>{});
    job.worker=await pending;
  }
  if(job.cancelled) throw new Error('Cancelled');
  const {data}=await job.worker.recognize(canvas);
  return data.text;
}
export async function read(file,job) {
  if (!file.size || file.size>maxBytes) fail('Choose a non-empty invoice up to 10 MB.');
  const b=new Uint8Array(await file.slice(0,12).arrayBuffer());
  const pdf=String.fromCharCode(...b.slice(0,5))==='%PDF-';
  const png=b[0]===137 && b[1]===80 && b[2]===78 && b[3]===71;
  if(!pdf&&!png&&!(b[0]===255&&b[1]===216&&b[2]===255)) fail('Use a PDF, JPEG or PNG file.');
  let pages=[],texts=[],scanned=0;
  async function add(canvas,text) {
    if(job.cancelled)throw new Error('Cancelled');
    if(text.replace(/\s/g,'').length<24 || !/\d/.test(text)){
      job.stage('Reading scan');
      text=await ocr(canvas,job);
      scanned++;
    }
    pages.push(canvas);texts.push(text);
  }
  if(pdf){
    const lib=await import('./lib/pdf.min.mjs');
    lib.GlobalWorkerOptions.workerSrc=library+'pdf.worker.min.mjs';
    job.loading=lib.getDocument({data:await file.arrayBuffer(),isEvalSupported:false,enableXfa:false,
      cMapUrl:library+'cmaps/',cMapPacked:true,standardFontDataUrl:library+'standard_fonts/',
      wasmUrl:library+'wasm/',maxImageSize:32000000});
    const doc=await job.loading.promise;
    if(doc.numPages>5) fail('This file has more than five pages. Split it into individual invoices.');
    for(let i=1;i<=doc.numPages;i++){
      if(job.cancelled)throw new Error('Cancelled');
      job.stage('Reading page '+i+' of '+doc.numPages);
      const page=await doc.getPage(i),view=page.getViewport({scale:1});
      const {canvas,scale}=canvasFor(view.width,view.height,2.7);
      await page.render({canvasContext:canvas.getContext('2d'),viewport:page.getViewport({scale})}).promise;
      const text=lines((await page.getTextContent()).items);
      await add(canvas,text);page.cleanup();
    }
  }else{
    const bitmap=await createImageBitmap(file);
    try {
      if(bitmap.width*bitmap.height>32000000)fail('Image too large. Resize to less than 32 megapixels.');
      const {canvas}=canvasFor(bitmap.width,bitmap.height,Math.max(1,1720/Math.max(bitmap.width,bitmap.height)));
      const ctx=canvas.getContext('2d');
      ctx.fillStyle='white';ctx.fillRect(0,0,canvas.width,canvas.height);
      ctx.drawImage(bitmap,0,0,canvas.width,canvas.height);
      await add(canvas,'');
    }finally{bitmap.close();}
  }
  const text=texts.join('\n').trim();
  if(!text)fail('No text found. Try a sharper, upright scan.');
  if(new Blob([text]).size>600000)fail('This invoice contains too much text. Split the document.');
  return {pages,text,method:scanned?'Local OCR':'PDF text'};
}
