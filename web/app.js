import {read} from './reader.js';
import {transaction} from './db.js';
const $=s=>document.querySelector(s), form=$('#form'), field=k=>form.elements.namedItem(k);
const keys=['vendor','number','date','currency','gst','subtotal','tax','total'];
let records=[],filtered=[],active=null,pages=[],page=0,current='home',editing=null,source='',dirty=false;
function el(tag,value,cls){
  const e=document.createElement(tag);
  if(value!==undefined)e.textContent=value;
  if(cls)e.className=cls;
  return e;
}
function icon(name){
  const ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg'),use=document.createElementNS(ns,'use');
  use.setAttribute('href','icons.svg#'+name);svg.setAttribute('aria-hidden','true');svg.append(use);return svg;
}
for(const i of document.querySelectorAll('[data-i]'))i.replaceWith(icon(i.dataset.i));
function notify(msg='',warning=true){
  const box=$('#notice');box.textContent=msg;box.hidden=!msg;box.classList.toggle('warn',warning);
}
function show(id){
  current=id;
  for(const node of document.querySelectorAll('main>section'))node.hidden=node.id!==id;
  for(const button of document.querySelectorAll('nav button')){
    if((button.id==='records')===(id==='library'))button.setAttribute('aria-current','page');
    else button.removeAttribute('aria-current');
  }
  window.scrollTo(0,0);notify();
}
function leave(){
  if(dirty&&!confirm('Discard this unsaved invoice?'))return false;
  if(active)cancel();
  dirty=false;pages=[];$('#preview').replaceChildren();$('#raw').textContent='';form.reset();return true;
}
function go(id){if(leave()){show(id);refresh();}}
for(const id of ['workspace','add'])$('#'+id).onclick=()=>go('home');
for(const id of ['records','viewAll'])$('#'+id).onclick=()=>go('library');
$('#help').onclick=()=>$('#guide').showModal();
$('#close').onclick=()=>$('#guide').close();
$('#discard').onclick=()=>go(editing?'library':'home');
window.onbeforeunload=e=>{if(dirty){e.preventDefault();e.returnValue=true;}};
async function post(route,text){
  const res=await fetch('/'+route,{method:'POST',body:text,headers:{'X-Folio':'1'}});
  if(!res.ok)throw new Error(res.status===413?'Reduce the document or export fewer rows.':'Check the document values and retry.');
  return res;
}
function stop(job){
  job.cancelled=true;
  job.worker?.terminate().catch(()=>{});
  job.loading?.destroy().catch(()=>{});
  clearTimeout(job.timeout);
}
function cancel(){if(active){stop(active);active=null;}show('home');}
$('#cancel').onclick=cancel;
async function openInvoice(file) {
  if(active||!file)return;
  const job=active={stage:text=>{if(!job.cancelled)$('#stage').textContent=text;}};
  job.timeout=setTimeout(()=>{if(job===active){cancel();notify('Reading timed out. Try a smaller invoice.');}},90000);
  show('progress');job.stage('Opening invoice');$('#reading').textContent=file.name;
  try {
    const doc=await read(file,job);
    if(active!==job)return;
    const f=await (await post('extract',doc.text)).json();
    if(active!==job)return;
    pages=doc.pages;source=file.name;$('#raw').textContent=doc.text;$('#filename').textContent=source;
    $('details').open=false;$('#preview').classList.remove('large');display(0);review(f,doc.method);
  }catch(e){
    if(active===job){
      show('home');
      const known=/^(Choose a|Use a|This (file|invoice|page)|Image too|No text|Reduce the|Check the document)/;
      notify(e.name==='PasswordException'?'This PDF is locked. Choose an unlocked copy.':known.test(e.message)?e.message:'Could not read this file. Check that Folio is running or try a clearer invoice.');
    }
  }finally{stop(job);if(job===active)active=null;}
}
$('#upload').onclick=()=>$('#file').click();
$('#file').onchange=e=>{openInvoice(e.target.files[0]);e.target.value='';};
for(const [id,name] of [['sample','Sample.pdf'],['scan','Scan.png']]){
  $('#'+id).onclick=async()=>{
    notify();
    try{
      const res=await fetch(name);if(!res.ok)throw new Error();
      const data=await res.blob();
      if(current==='home')openInvoice(new File([data],name,{type:data.type}));
    }catch{notify('Restart Folio to access the samples.');}
  };
}
const drop=$('#drop');
window.addEventListener('dragover',e=>e.preventDefault());
window.addEventListener('drop',e=>e.preventDefault());
drop.ondragover=e=>{e.preventDefault();drop.classList.add('drag');};
drop.ondragleave=()=>drop.classList.remove('drag');
drop.ondrop=e=>{
  e.preventDefault();drop.classList.remove('drag');
  if(e.dataTransfer.files.length!==1)notify('Drop one invoice at a time.');
  else openInvoice(e.dataTransfer.files[0]);
};
function display(n){
  page=n;$('#preview').replaceChildren(pages[n]);$('#preview').scrollTo(0,0);
  $('#prev').disabled=n===0;$('#next').disabled=n===pages.length-1;$('#page').textContent=(n+1)+' / '+pages.length;
  $('#zoom').replaceChildren(icon($('#preview').classList.contains('large')?'ZoomOut':'ZoomIn'));
}
$('#prev').onclick=()=>display(page-1);$('#next').onclick=()=>display(page+1);
$('#zoom').onclick=()=>{$('#preview').classList.toggle('large');display(page);};
function review(data,method){
  editing=data.id?data:null;dirty=true;
  $('.split').classList.toggle('edit',!!editing);$('#method').textContent=method;
  $('#guidance').textContent=editing?'Check changes against your original document.':'Check suggestions against the invoice. Numeric dates use day first.';
  form.reset();
  for(const k of keys)field(k).value=data[k]||'';
  $('#formError').textContent='';show('review');calculate();
}
function calculate(){
  const amounts=['subtotal','tax','total'].map(k=>{
    const f=field(k),v=f.value.trim();
    f.setCustomValidity(v&&!/^\d{1,12}(?:\.\d{1,2})?$/.test(v)?'Use up to 12 digits and 2 decimals without commas.':'');
    return !v||f.validationMessage?null:Math.round(Number(v)*100);
  });
  const out=$('#math'),complete=amounts.every(v=>v!==null),correct=complete&&amounts[0]+amounts[1]===amounts[2];
  out.classList.toggle('warn',!correct);
  out.textContent=correct?'Subtotal and tax match the invoice total.':complete?'Amounts differ. Check discounts, shipping and rounding before saving.':'Check the total manually. Enter all three amounts to compare them.';
}
form.oninput=e=>{
  if(e.target!==field('verified'))field('verified').checked=false;
  $('#formError').textContent='';calculate();
};
form.onsubmit=async e=>{
  e.preventDefault();calculate();if(!form.reportValidity())return;
  const data=Object.fromEntries(keys.map(k=>[k,field(k).value.trim()]));
  data.gst=data.gst.toUpperCase();
  if(!data.vendor||!data.number)return $('#formError').textContent='Provide a vendor and invoice number.';
  $('.save').disabled=true;
  try{
    await transaction('save',{...data,source:editing?.source||source,id:editing?.id||crypto.randomUUID(),version:editing?.version||0});
    dirty=false;$('#search').value='';leave();show('library');
    if(await refresh())notify('Saved '+data.number+' in this browser.',false);
  }catch(err){
    $('#formError').textContent=err.name==='ConstraintError'?'This vendor and invoice number are already saved. Edit the existing record instead.':err.message;
  }finally{$('.save').disabled=false;}
};
function action(name,label,handler){
  const b=el('button',undefined,'icon');b.setAttribute('aria-label',label);b.title=label;b.append(icon(name));b.onclick=handler;return b;
}
function render(container,items){
  const box=$(container);box.replaceChildren();
  if(!items.length){
    const empty=el('div',undefined,'empty');
    empty.append(icon('FolderOpen'),el('b',records.length?'No matches':'No invoices saved yet'),el('p',records.length?'Try a different search.':'Reviewed invoices will appear here.'));box.append(empty);
  }
  for(const item of items){
    const row=el('div',undefined,'record'),vendor=el('b',item.vendor),btns=el('div',undefined,'row');
    vendor.append(el('small',item.source));
    const amount=new Intl.NumberFormat('en-IN',{style:'currency',currency:item.currency}).format(+item.total);
    btns.append(action('Pencil','Edit '+item.number,()=>review(item,'Saved')),action('Trash2','Delete '+item.number,async()=>{
      if(!confirm('Delete '+item.number+' from this browser?'))return;
      try{await transaction('remove',item);notify();await refresh();}catch(e){notify(e.message);}
    }));
    row.append(vendor,el('span',item.number),el('span',item.date),el('span',amount,'amount'),btns);box.append(row);
  }
}
function search(){
  const term=$('#search').value.toLowerCase().trim();
  filtered=records.filter(r=>[r.vendor,r.number,r.source].some(v=>v.toLowerCase().includes(term)));
  $('#matches').textContent=filtered.length+' of '+records.length+' invoices · Excel includes matching records';
  $('#export').disabled=!filtered.length;render('#list',filtered);
}
$('#search').oninput=search;
async function refresh(){
  try{records=await transaction('read');$('#count').textContent=records.length;render('#recent',records.slice(0,3));search();return true;}
  catch{notify('Browser storage is unavailable. Enable local site data or reopen in a normal browser window.');return false;}
}
$('#export').onclick=async()=>{
  if(!filtered.length)return;
  if(filtered.length>5000)return notify('Filter to 5,000 invoices or fewer for one export.');
  const body=filtered.map(r=>[...keys,'source'].map(k=>encodeURIComponent(r[k])).join('\t')).join('\n');
  try{
    const blob=await (await post('export',body)).blob(),a=el('a');
    a.href=URL.createObjectURL(blob);a.download='Folio-'+new Date().toISOString().slice(0,10)+'.xlsx';a.click();
    setTimeout(()=>URL.revokeObjectURL(a.href),30000);
  }catch{notify('Export failed. Check the Java server and try a smaller selection.');}
};
refresh();
