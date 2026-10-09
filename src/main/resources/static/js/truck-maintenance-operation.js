document.addEventListener('click',async event=>{
    const button=event.target.closest('.maintenance-garage-notify');if(!button || button.disabled)return;
    const panel=button.closest('.maintenance-operation-panel');
    const panels=Array.from(document.querySelectorAll('.maintenance-operation-panel')).filter(item=>item.dataset.maintenanceRecord===panel.dataset.maintenanceRecord);
    const buttons=panels.map(item=>item.querySelector('.maintenance-garage-notify')).filter(item=>item && !item.classList.contains('is-notified'));
    const labels=new Map(buttons.map(item=>[item,item.querySelector('span').textContent]));
    const result=panel.querySelector('.maintenance-operation-result');
    buttons.forEach(item=>{item.disabled=true;item.querySelector('span').textContent=item.dataset.sending;});result.hidden=true;
    let notified=false;
    try{
        const token=document.querySelector('meta[name="_csrf"]');const name=document.querySelector('meta[name="_csrf_header"]');const headers={'X-Requested-With':'XMLHttpRequest'};if(token && name)headers[name.content]=token.content;
        const response=await fetch(button.dataset.url,{method:'POST',headers});
        if(!response.ok){let message=button.dataset.failed;if((response.headers.get('content-type') || '').includes('json')){const data=await response.json();message=data.message || message;}throw new Error(message);}
        const data=await response.json();notified=data.notified===true;
        panels.forEach(item=>{const arrival=item.querySelector('.maintenance-operation-arrival');arrival.textContent=data.arrival;arrival.hidden=false;});
        result.textContent=data.message;result.hidden=false;
    }catch(error){result.textContent=error instanceof SyntaxError ? button.dataset.failed : error.message || button.dataset.failed;result.hidden=false;}
    finally{
        buttons.forEach(item=>{item.disabled=notified;item.classList.toggle('is-notified',notified);item.querySelector('span').textContent=notified?item.dataset.notified:labels.get(item);if(notified)item.querySelector('i').className='fas fa-check-circle';});
    }
});
