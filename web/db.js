const ready=new Promise((resolve,reject)=>{
  const request=indexedDB.open('FolioLedger',1);
  request.onupgradeneeded=()=>{
    const store=request.result.createObjectStore('invoices',{keyPath:'id'});
    store.createIndex('identity','identity',{unique:true});
  };
  request.onsuccess=()=>resolve(request.result);
  request.onerror=()=>reject(request.error);
  request.onblocked=()=>reject(new Error('Close other Folio tabs and reload.'));
});
export async function transaction(kind,record) {
  const db=await ready;
  return new Promise((resolve,reject)=>{
    const tx=db.transaction('invoices',kind==='read'?'readonly':'readwrite'), store=tx.objectStore('invoices');
    let error,rows;
    tx.oncomplete=()=>resolve(rows);
    tx.onabort=()=>reject(error||tx.error||new Error('Browser storage is not available.'));
    if(kind==='read'){
      const query=store.getAll();
      query.onsuccess=()=>{rows=query.result.sort((a,b)=>b.saved-a.saved);};
    }else{
      const existing=store.get(record.id);
      existing.onsuccess=()=>{
        if((existing.result?.version??0)!==record.version){
          error=new Error('This record changed in another tab. Reload before editing.');tx.abort();return;
        }
        if(kind==='remove'){store.delete(record.id);return;}
        const normalize=s=>s.normalize('NFKC').toUpperCase().replace(/\s+/g,'');
        store.put({...record,identity:[normalize(record.vendor),normalize(record.number)],version:record.version+1,saved:Date.now()});
      };
    }
  });
}
