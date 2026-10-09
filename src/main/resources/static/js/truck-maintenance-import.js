document.addEventListener('DOMContentLoaded',()=>{
    const dialog=document.getElementById('maintenance-import-dialog');if(!dialog)return;
    const body=document.getElementById('maintenance-import-body');
    let request,generation=0,busy=false;
    const close=()=>{if(!busy)dialog.close();};
    dialog.addEventListener('cancel',event=>{if(busy)event.preventDefault();});
    dialog.addEventListener('close',()=>{generation++;if(request)request.abort();});
    document.addEventListener('click',async event=>{
        if(event.target.closest('[data-import-close]')){close();return;}
        const trigger=event.target.closest('[data-maintenance-import]');if(!trigger || busy)return;
        const current=++generation;if(request)request.abort();request=new AbortController();
        body.replaceChildren();const loading=document.createElement('p');loading.className='modal-loader';loading.textContent=dialog.dataset.loading;body.append(loading);dialog.showModal();
        try{
            const response=await fetch(trigger.dataset.modalUrl,{signal:request.signal,headers:{'X-Requested-With':'XMLHttpRequest'}});
            if(!response.ok || response.redirected)throw new Error(dialog.dataset.error);
            const html=new DOMParser().parseFromString(await response.text(),'text/html');if(current!==generation)return;
            if(!html.querySelector('#maintenance-import-form'))throw new Error(dialog.dataset.error);
            body.replaceChildren(...html.body.childNodes);bindForm();
        }catch(error){if(error.name==='AbortError' || current!==generation)return;body.replaceChildren();const message=document.createElement('p');message.className='notice bad';message.setAttribute('role','alert');message.textContent=dialog.dataset.error;body.append(message);}
    });
    function bindForm(){
        const form=body.querySelector('#maintenance-import-form'),input=form.querySelector('[type="file"]'),drop=form.querySelector('[data-import-drop]'),error=form.querySelector('[data-import-error]'),submit=form.querySelector('[data-import-submit]');
        let selectedFile;const filename=form.querySelector('[data-import-file-name]'),emptyLabel=filename.textContent;
        const showError=message=>{error.textContent=message;error.hidden=false;};
        const reject=message=>{selectedFile=undefined;input.value='';filename.textContent=emptyLabel;showError(message);};
        const selectFiles=files=>{
            if(busy)return;error.hidden=true;
            if(files.length!==1){reject(form.dataset.countError);return;}
            const file=files[0];if(!/\.(xlsx|xls)$/i.test(file.name)){reject(form.dataset.fileError);return;}
            if(file.size===0 || file.size>5*1024*1024){reject(form.dataset.sizeError);return;}
            selectedFile=file;filename.textContent=file.name+' · '+(file.size/1024).toFixed(1)+' KB';
        };
        form.querySelector('[data-import-pick]').addEventListener('click',()=>{if(!busy)input.click();});
        input.addEventListener('change',()=>{if(input.files.length)selectFiles(input.files);});
        for(const name of ['dragenter','dragover'])drop.addEventListener(name,event=>{event.preventDefault();if(!busy)drop.classList.add('is-dragging');});
        drop.addEventListener('dragleave',event=>{if(!drop.contains(event.relatedTarget))drop.classList.remove('is-dragging');});
        drop.addEventListener('drop',event=>{event.preventDefault();drop.classList.remove('is-dragging');selectFiles(event.dataTransfer.files);});
        form.addEventListener('submit',async event=>{
            event.preventDefault();if(busy)return;if(!selectedFile){showError(form.dataset.fileError);return;}
            busy=true;error.hidden=true;form.setAttribute('aria-busy','true');form.querySelectorAll('button,input[type="file"]').forEach(item=>item.disabled=true);dialog.querySelectorAll('[data-import-close]').forEach(item=>item.disabled=true);
            const label=submit.querySelector('span'),original=label.textContent;label.textContent=dialog.dataset.uploading;
            let saved=false;
            try{
                const headers={'X-Requested-With':'XMLHttpRequest'},token=document.querySelector('meta[name="_csrf"]'),name=document.querySelector('meta[name="_csrf_header"]');if(token && name)headers[name.content]=token.content;
                const data=new FormData(form);data.set('file',selectedFile,selectedFile.name);
                const response=await fetch(form.action,{method:'POST',headers,body:data});
                if(response.redirected)throw new Error(dialog.dataset.error);
                const result=await response.json();if(!response.ok)throw new Error(result.message || dialog.dataset.error);saved=true;
                body.replaceChildren();const success=document.createElement('p');success.className='notice good';success.setAttribute('role','status');success.textContent=dialog.dataset.success.replace('{0}',String(result.inserted));body.append(success);
                try{if(!window.MaintenanceRecords)throw new Error();await window.MaintenanceRecords.refreshAfterImport();}catch(_){const warning=document.createElement('p');warning.textContent=dialog.dataset.refreshError;body.append(warning);}
                const done=document.createElement('button');done.type='button';done.className='button';done.dataset.importClose='';done.textContent=dialog.dataset.done;body.append(done);
            }catch(failure){showError(failure instanceof SyntaxError?dialog.dataset.error:failure.message);}
            finally{
                busy=false;dialog.querySelectorAll('[data-import-close]').forEach(item=>item.disabled=false);
                if(!saved){form.removeAttribute('aria-busy');form.querySelectorAll('button,input[type="file"]').forEach(item=>item.disabled=false);label.textContent=original;}
            }
        });
        form.querySelector('[data-import-pick]').focus();
    }
});
