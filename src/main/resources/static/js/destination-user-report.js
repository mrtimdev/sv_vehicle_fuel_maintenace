document.addEventListener('DOMContentLoaded', () => {
    const root=document.getElementById('destination-user-report'); if(!root) return;
    const form=document.getElementById('dr-filters'), state=document.getElementById('dr-state'), body=document.getElementById('dr-body');
    const wrap=document.getElementById('dr-table-wrap'), cards=document.getElementById('dr-cards'), pager=document.getElementById('dr-pagination');
    let page=0, request, generation=0, debounce;
    const fields=['query','startDate','endDate','size','sortBy','order'];
    const initial=new URLSearchParams(location.search); fields.forEach(name=>{if(initial.has(name)) form.elements.namedItem(name).value=initial.get(name);});
    page=Math.max(0,parseInt(initial.get('page'),10)||0);
    const calendars=typeof window.flatpickr==='function'?[...form.querySelectorAll('.dr-date')].map(input=>flatpickr(input,{dateFormat:'Y-m-d',altInput:true,altFormat:'M d, Y',allowInput:true,defaultDate:input.value||null})):[];
    const node=(tag,text,cls)=>{const el=document.createElement(tag); if(cls) el.className=cls; if(text!==undefined) el.textContent=text??'—'; return el;};
    const button=(text,action)=>{const b=node('button',text,'dr-button'); b.type='button'; b.addEventListener('click',action); return b;};
    const number=value=>new Intl.NumberFormat('en-US',{maximumFractionDigits:2}).format(value??0);
    const date=(value,time=false)=>{if(!value)return '—'; const at=new Date(time?value:value+'T00:00:00'); return Number.isNaN(at.getTime())?value:new Intl.DateTimeFormat('en-US',{year:'numeric',month:'short',day:'2-digit',...(time?{hour:'2-digit',minute:'2-digit',hour12:true}:{})}).format(at);};
    const notice=text=>{const el=document.getElementById('dr-notice');el.hidden=false;el.textContent=text;};
    async function check(response) {
        if(response.redirected) throw Error('Your session may have expired. Reload the page and sign in.');
        if(!response.ok) {let data={};try{data=await response.json();}catch(_){}throw Error(data.detail||data.message||(response.status===403?'Access denied. Sign in with an authorized account.':response.status===400?'Check the date range, search, and pagination filters.':'Unable to load the report. Please try again.'));}
        return response;
    }
    const invoiceFields=[['khb','KHB'],['generalCargo','General Cargo'],['blSoNo','BL/SO No.'],['eirOut','EIR Out'],['eirIn','EIR In'],['deliveryNote','Delivery Note'],['receipt','Receipt'],['other','Other']];
    function status(record) {return node('span',record.status==='COMPLETED'?'Completed':'Pending','dr-status'+(record.status==='COMPLETED'?' completed':''));}
    let loading=false, lastLoaded=-1, totalPages=0, totalElements=0, appendFailed=false;
    let applied=new URLSearchParams(new FormData(form));
    const more=document.getElementById('dr-more');
    const skeleton=document.getElementById('dr-skeleton');
    const tableLoading=document.getElementById('dr-table-loading');
    const mobileLoading=document.getElementById('dr-mobile-loading');
    const mobile=()=>window.matchMedia('(max-width:767px)').matches;
    function placeholder(kind,count) {
        const group=node('div',undefined,'dr-skeleton-'+kind);group.setAttribute('aria-hidden','true');
        for(let i=0;i<count;i++){const item=node('div',undefined,'dr-skeleton-item');for(let j=0;j<(kind==='table'?7:4);j++)item.append(node('span',undefined,'dr-shimmer'));group.append(item);}return group;
    }
    skeleton.append(placeholder('table',6),placeholder('cards',3));
    tableLoading.querySelector('td').append(placeholder('table',3));mobileLoading.append(placeholder('cards',2));
    function loadingUI(append) {
        root.querySelector('#dr-results').setAttribute('aria-busy','true');
        if(append){tableLoading.hidden=false;mobileLoading.hidden=false;more.replaceChildren(node('span','Loading more destinations…'));}
        else{document.getElementById('dr-export').disabled=true;state.hidden=true;skeleton.hidden=false;wrap.hidden=cards.hidden=true;pager.hidden=true;more.replaceChildren();}
    }
    function pagination() {
        document.getElementById('dr-summary').textContent=`${number(totalElements)} ${totalElements===1?'record':'records'}${totalPages?' · Page '+(page+1)+' of '+totalPages:''}`;
        pager.replaceChildren();pager.hidden=totalPages<2;if(totalPages<2)return;
        const add=(label,target,disabled=false)=>{const b=button(label,()=>jump(target));b.disabled=disabled;if(target===page&&/^\d+$/.test(label))b.setAttribute('aria-current','page');pager.append(b);};
        add('Prev',page-1,page===0);const start=Math.floor(page/10)*10,end=Math.min(start+10,totalPages);
        if(start>0){add('1',0);pager.append(node('span','…'));}for(let i=start;i<end;i++)add(String(i+1),i);if(end<totalPages){pager.append(node('span','…'));add(String(totalPages),totalPages-1);}add('Next',page+1,page+1>=totalPages);
    }
    function locationPage(){const p=new URLSearchParams(applied);p.set('page',page);history.replaceState(null,'',location.pathname+'?'+p);}
    function moreUI(){more.replaceChildren();if(lastLoaded+1<totalPages)more.append(button('Load more destinations',()=>load(lastLoaded+1,true)));else if(totalElements)more.append(node('span','All matching records in this scroll range have been loaded.'));}
    function render(data,append) {
        if(!append){body.replaceChildren();cards.replaceChildren();wrap.scrollTop=0;}
        data.records.forEach((record,index)=>{
            const values=[data.page*data.size+index+1,date(record.date),record.truck,number(record.distance)+' km',null,record.code,record.destination,...invoiceFields.map(([key])=>number(record[key])),number(record.total),record.note||'—',date(record.createdAt,true),record.createdBy||'—'];
            const row=node('tr');row.dataset.page=data.page;if(index===0)row.dataset.pageStart=data.page;
            values.forEach((value,col)=>{const cell=node('td',value);if(col===4)cell.replaceChildren(status(record));row.append(cell);});body.append(row);
            const card=node('article',undefined,'dr-card');card.dataset.page=data.page;if(index===0)card.dataset.pageStart=data.page;
            const header=node('header');header.append(node('h2',record.truck||'No truck'),status(record));card.append(header,node('p',date(record.date)+' · '+number(record.distance)+' km'),node('p',record.destination||'—'),node('small',record.code||'—'));
            const invoices=node('div',undefined,'dr-invoices');invoiceFields.forEach(([key,label])=>{const item=node('span');item.append(node('span',label),node('strong',number(record[key])));invoices.append(item);});card.append(invoices,node('p','Total: '+number(record.total)));if(record.note)card.append(node('p',record.note));card.append(node('small','Created: '+date(record.createdAt,true)+(record.createdBy?' · '+record.createdBy:'')));cards.append(card);
        });
        totalPages=data.totalPages;totalElements=data.totalElements;lastLoaded=data.page;
        if(!append)page=data.page;
        const empty=!body.children.length;state.hidden=!empty;wrap.hidden=cards.hidden=empty;if(empty)state.textContent='No destinations match these filters.';
        pagination();locationPage();moreUI();
    }
    function activePage() {
        if(!totalPages||loading)return;
        const container=mobile()?cards:body;
        const line=mobile()?90:wrap.getBoundingClientRect().top+wrap.querySelector('thead').getBoundingClientRect().height+10;
        const markers=[...container.querySelectorAll('[data-page-start]')];if(!markers.length)return;
        let active=Number(markers[0].dataset.pageStart);
        for(const marker of markers){if(marker.getBoundingClientRect().top<=line)active=Number(marker.dataset.pageStart);else break;}
        if(active!==page){page=active;pagination();locationPage();}
    }
    function jump(target) {
        if(target<0||target>=totalPages)return;
        const marker=(mobile()?cards:body).querySelector(`[data-page-start="${target}"]`);
        if(marker){
            page=target;pagination();locationPage();const behavior=window.matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth';
            if(mobile())marker.scrollIntoView({block:'start',behavior});
            else{const top=wrap.scrollTop+marker.getBoundingClientRect().top-wrap.getBoundingClientRect().top-wrap.querySelector('thead').getBoundingClientRect().height;wrap.scrollTo({top,behavior});wrap.scrollIntoView({block:'start',behavior});}
        }
        else load(target,false,true);
    }
    async function load(target=0,append=false,scrollAfter=false) {
        if(append&&(loading||target!==lastLoaded+1||target>=totalPages))return;
        if(!append){request?.abort();applied=new URLSearchParams(new FormData(form));appendFailed=false;}
        request=new AbortController();const version=++generation;loading=true;loadingUI(append);
        if(!append){body.replaceChildren();cards.replaceChildren();lastLoaded=-1;}
        try {
            const p=new URLSearchParams(applied);p.set('page',target);
            const response=await check(await fetch('/destinations/user-report/data?'+p,{signal:request.signal,headers:{'X-Requested-With':'XMLHttpRequest'}}));const data=await response.json();
            if(version!==generation)return;
            if(target>0&&target>=data.totalPages)return load(Math.max(0,data.totalPages-1),false,scrollAfter);
            appendFailed=false;render(data,append);
            if(scrollAfter)root.querySelector('#dr-results').scrollIntoView({block:'start'});
        } catch(error) {
            if(error.name==='AbortError'||version!==generation)return;
            if(append){appendFailed=true;more.replaceChildren(node('span',error.message),button('Retry loading more',()=>load(target,true)));}
            else{state.hidden=false;state.replaceChildren(node('p',error.message),button('Try again',()=>load(target)));document.getElementById('dr-summary').textContent='';}
        } finally {
            if(version===generation){loading=false;document.getElementById('dr-export').disabled=!body.children.length;skeleton.hidden=true;tableLoading.hidden=mobileLoading.hidden=true;root.querySelector('#dr-results').setAttribute('aria-busy','false');}
        }
    }
    let frame;
    function scrollUpdate(){if(frame)return;frame=requestAnimationFrame(()=>{
        frame=null;activePage();if(loading||appendFailed||lastLoaded<0||lastLoaded+1>=totalPages)return;
        const nearEnd=mobile()?cards.getBoundingClientRect().bottom<window.innerHeight+600:wrap.scrollHeight-wrap.scrollTop-wrap.clientHeight<300;
        if(nearEnd)load(lastLoaded+1,true);
    });}
    window.addEventListener('scroll',scrollUpdate,{passive:true});wrap.addEventListener('scroll',scrollUpdate,{passive:true});window.addEventListener('resize',scrollUpdate);
    form.addEventListener('submit',event=>{event.preventDefault();clearTimeout(debounce);load(0);});
    form.elements.namedItem('query').addEventListener('input',()=>{clearTimeout(debounce);debounce=setTimeout(()=>load(0),350);});
    document.getElementById('dr-reset').addEventListener('click',()=>{clearTimeout(debounce);form.reset();calendars.forEach(calendar=>calendar.clear());load(0);});document.getElementById('dr-refresh').addEventListener('click',()=>load(page));
    document.getElementById('dr-export').addEventListener('click',async event=>{const trigger=event.currentTarget;trigger.disabled=true;notice('Preparing Excel export…');try{const p=new URLSearchParams(applied);p.set('page',page);p.set('scope',document.getElementById('dr-export-scope').value);const response=await check(await fetch('/destinations/user-report/export?'+p));if(!response.headers.get('Content-Type')?.includes('spreadsheetml'))throw Error('Unexpected export response. Reload and try again.');const url=URL.createObjectURL(await response.blob());const link=node('a');link.href=url;link.download='destinations-report.xlsx';document.body.append(link);link.click();link.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);notice('Excel export prepared.');}catch(error){notice(error.message);}finally{trigger.disabled=false;}});
    load(page);
});
