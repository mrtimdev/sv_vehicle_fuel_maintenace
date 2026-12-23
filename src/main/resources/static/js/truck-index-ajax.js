/* Both truck index pages share this jQuery AJAX lifecycle. */
jQuery(function ($) {
    const root = $('[data-truck-index]');
    if (!root.length) return;
    const base = root.attr('data-base');
    const results = $('#truck-index-results');
    const selected = new Map();
    let current = new URL(location.href);
    let headerObserver;
    let request, generation = 0, loading = false, mutating = false, exporting = false;
    const csrf = () => { const token=$('meta[name="_csrf"]').attr('content'), name=$('meta[name="_csrf_header"]').attr('content'); return token && name ? {[name]:token} : {}; };
    function message(text, error=false) { $('#truck-index-message').text(text).attr('class', 'truck-index-message' + (error?' truck-index-error':'')); }
    function errorMessage(xhr, fallback) { return xhr.responseJSON?.message || xhr.responseJSON?.detail || xhr.responseJSON?.error || fallback; }
    function closeMenu() { document.dispatchEvent(new Event('truck-index-close-menu')); $('#action-dropdown-panel').hide().empty(); }
    function updateSelection() {
        const rows=results.find('.truck-select-row');
        let checked=0, protectedCount=0;
        selected.forEach(value => {if(!value) protectedCount++;});
        rows.each(function(){ const on=selected.has(this.value); this.checked=on; if(on) checked++; $(this).closest('tr,article').toggleClass('truck-row-selected',on); });
        root.find('.truck-select-page').prop('checked',rows.length>0 && checked===rows.length).prop('indeterminate',checked>0 && checked<rows.length).prop('disabled',loading || !rows.length || mutating);
        $('#truck-selection-count').text(`${selected.size} selected${protectedCount ? ' · '+protectedCount+' protected from deletion' : ''}`);
        $('#truck-clear-selection').prop('disabled',!selected.size || mutating);
        $('#truck-delete-selected').prop('disabled',!selected.size || protectedCount>0 || loading || mutating).attr('title',protectedCount?'Unselect deducted or revised records before deleting.':'Delete selected records');
        $('#truck-export').prop('disabled',loading || exporting || mutating || ($('#truck-export-scope').val()==='selected' ? !selected.size : Number(results.attr('data-total')||0)===0));
    }
    function skeleton() {
        const table=results.find('.sticky-table').first();
        if (table.length) {
            const headings=table.find('thead tr').first().children('th');
            const columns=headings.toArray().reduce((sum,cell)=>sum+cell.colSpan,0);
            const cells=Array.from({length:columns},()=>'<td><span class="truck-cell-placeholder"></span></td>').join('');
            table.children('tbody').attr('class','truck-table-loading').html(('<tr aria-hidden="true">'+cells+'</tr>').repeat(6));
            results.find('.sticky-table-wrap').attr('aria-busy','true');
            measureInvoiceHeader();
        } else {
            results.html('<div class="truck-index-skeleton" role="status"><span>Loading truck records…</span>'+ '<div></div>'.repeat(6)+'</div>');
        }
    }
    function measureInvoiceHeader() {
        headerObserver?.disconnect();
        const heading=results.find('.invoice-verify-group-heading')[0];
        if (!heading) return;
        const table=heading.closest('table');
        const update=()=>{
            table.style.setProperty('--invoice-header-height',heading.getBoundingClientRect().height+'px');
            table.style.setProperty('--truck-table-viewport',table.parentElement.clientWidth+'px');
        };
        headerObserver=new ResizeObserver(update);
        headerObserver.observe(heading);
        headerObserver.observe(table.parentElement);
        update();
    }
    function fuelStatusForSync(state) {
        return state === 'NOT_SYNCED' ? 'PENDING' : state === 'NONE' ? 'DEDUCTED' : '';
    }
    function restoreFilters(url) {
        $('#filterContent [name]').each(function(){const value=url.searchParams.get(this.name)||''; if(this._flatpickr) this._flatpickr.setDate(value || null,false,'M d, Y'); else $(this).val(value);});
    }
    function load(url=current, historyMode='replace', reset=false) {
        const target=new URL(url,location.origin);
        ['export','all'].forEach(key=>target.searchParams.delete(key));
        target.pathname=base;
        const syncStatus = target.searchParams.get('syncStatus');
        if (syncStatus) target.searchParams.set('status', fuelStatusForSync(syncStatus));
        if(reset) selected.clear();
        const ticket=++generation;
        request?.abort(); headerObserver?.disconnect(); loading=true; closeMenu(); skeleton(); results.attr('aria-busy','true'); updateSelection();
        request=$.ajax({url:base+'/data'+target.search,dataType:'html',headers:{'X-Requested-With':'XMLHttpRequest'}})
            .done(function(html){
                if(ticket!==generation) return;
                const nodes=$($.parseHTML(html,document,false));
                const fragment=nodes.filter('#truck-index-results').add(nodes.find('#truck-index-results')).first();
                if(!fragment.length){message('Your session has ended. Please sign in again.',true);results.empty();return;}
                results.empty().append(fragment.contents());
                ['data-page','data-pages','data-size','data-total'].forEach(name=>results.attr(name,fragment.attr(name)));
                results.find('.truck-select-row').each(function(){if(selected.has(this.value))selected.set(this.value,$(this).attr('data-can-delete')==='true');});
                target.searchParams.set('page',results.attr('data-page')||'0');target.searchParams.set('size',results.attr('data-size')||'20');
                current=target;
                if(historyMode==='push' && location.pathname+location.search!==target.pathname+target.search)history.pushState(null,'',target.pathname+target.search);
                else if(historyMode!=='none')history.replaceState(null,'',target.pathname+target.search);
                restoreFilters(target);
                measureInvoiceHeader();
                results.find('.sticky-table-wrap').on('scroll.truckIndex',function(){
                    if ($('#action-dropdown-panel').is(':visible')) closeMenu();
                });
                const duplicate=root.find('a[href^="/duplicate-data"]');
                if(duplicate.length){const q=new URLSearchParams(target.search);q.delete('page');q.delete('size');['startDate','endDate'].forEach(key=>{const value=q.get(key);if(value && window.flatpickr){const date=flatpickr.parseDate(value,'M d, Y');if(date)q.set(key,flatpickr.formatDate(date,'Y-m-d'));}});duplicate.attr('href','/duplicate-data?'+q.toString());}
            }).fail(function(xhr,status){
                if(status==='abort'||ticket!==generation)return;
                results.empty().append($('<p>').text(errorMessage(xhr,'Unable to load records. Please try again.')),$('<button type="button" class="truck-bulk-button truck-bulk-export">Retry</button>').on('click',()=>load(target,historyMode)));
            }).always(function(){if(ticket===generation){loading=false;results.attr('aria-busy','false');updateSelection();}});
        return request;
    }
    root.on('change','.truck-select-row',function(){ if(this.checked)selected.set(this.value,$(this).attr('data-can-delete')==='true');else selected.delete(this.value);updateSelection(); });
    root.on('change','.truck-select-page',function(){const on=this.checked;results.find('.truck-select-row').each(function(){if(on)selected.set(this.value,$(this).attr('data-can-delete')==='true');else selected.delete(this.value);});updateSelection();});
    $('#truck-clear-selection').on('click',()=>{selected.clear();updateSelection();});
    $('#truck-export-scope').on('change',updateSelection);
    root.on('submit','form[method="get"]',function(event){event.preventDefault();const url=new URL(base,location.origin);url.search=new URLSearchParams($(this).serialize());url.searchParams.set('page','0');if(!url.searchParams.has('size'))url.searchParams.set('size',current.searchParams.get('size')||'20');load(url,'push',this.id==='filterContent');});
    root.on('change', '#syncStatus', function () {
        if (this.value) $('#filterContent [name="status"]').val(fuelStatusForSync(this.value));
    });
    root.on('change', '#filterContent [name="status"]', function () {
        if (this.value !== fuelStatusForSync($('#syncStatus').val())) $('#syncStatus').val('');
    });
    root.on('change','[data-truck-page-size]',function(){ $(this.form).trigger('submit'); });
    root.on('click','#toggleFilter',function(event){event.preventDefault();$('#filterContent').stop(true,true).slideToggle();});
    root.on('click','.maintenance-toggle',function(){ $(this).next('.maintenance-details').stop(true,true).slideToggle(200);$(this).find('i').toggleClass('fa-eye fa-eye-slash'); });
    $(document).on('click','a',function(event){
        const href=$(this).attr('href');if(!href)return;
        const url=new URL(href,location.origin);if(url.origin!==location.origin)return;
        if(url.pathname===base && root.has(this).length){event.preventDefault();if(!url.search)restoreFilters(url);load(url,'push',!url.search);}
        else if(url.pathname.startsWith(base+'/delete/')){event.preventDefault();deleteRecords([Number(url.pathname.split('/').pop())]);}
        else if(url.pathname===base+'/status/update'){event.preventDefault();changeStatus(url.href);}
    });
    function deleteRecords(ids) {
        if(mutating || !ids.length || !window.confirm(`Delete ${ids.length} selected record${ids.length===1?'':'s'}? This cannot be undone.`))return;
        mutating=true;closeMenu();updateSelection();message('Deleting selected records…');
        $.ajax({url:base+'/ajax/delete',method:'POST',contentType:'application/json',data:JSON.stringify({ids}),headers:csrf()})
            .done(function(data){ids.forEach(id=>selected.delete(String(id)));message(data.message);load();})
            .fail(function(xhr){message(errorMessage(xhr,'Unable to confirm deletion. Refresh the list before retrying.'),true);})
            .always(function(){mutating=false;updateSelection();});
    }
    $('#truck-delete-selected').on('click',()=>deleteRecords([...selected.keys()].map(Number)));
    root.on('click', '.distance-sync-retry', function () {
        if (mutating || loading || this.disabled) return;
        const button = $(this);
        const id = button.attr('data-record-id');
        mutating = true;
        button.prop('disabled', true).find('span').text('Syncing…');
        updateSelection();
        message('Syncing distance for record #' + id + '…');
        $.ajax({url: base + '/ajax/distance-sync/' + encodeURIComponent(id), method: 'POST', headers: csrf(), dataType: 'json'})
            .done(data => message(data.message))
            .fail(xhr => message(errorMessage(xhr, 'Unable to confirm distance sync. Check the record before retrying.'), true))
            .always(() => {
                mutating = false;
                load();
            });
    });
    function changeStatus(url) {
        if(mutating)return;
        const params=new URL(url,location.origin).searchParams;params.delete('backUrl');
        mutating=true;updateSelection();message('Updating fuel status…');
        $.ajax({url:base+'/ajax/status',method:'POST',data:params.toString(),headers:csrf()})
            .done(function(data){$('#deduction-date-modal').addClass('hidden');message(data.message);load();})
            .fail(function(xhr){message(errorMessage(xhr,'Unable to update fuel status.'),true);})
            .always(function(){mutating=false;updateSelection();});
    }
    root.on('submit','form[action]',function(event){
        const url=new URL(this.action,location.origin);
        if(base!=='/company-small-trucks' || !/^\/company-small-trucks\/\d+\/clear$/.test(url.pathname))return;
        event.preventDefault();if(mutating)return;
        const id=url.pathname.split('/')[2];mutating=true;updateSelection();message('Clearing record from report…');
        $.ajax({url:base+'/ajax/clear/'+encodeURIComponent(id),method:'POST',headers:csrf()})
            .done(data=>{message(data.message);load();})
            .fail(xhr=>message(errorMessage(xhr,'Unable to clear this record.'),true))
            .always(()=>{mutating=false;updateSelection();});
    });
    $(document).on('truck-index-status',(_,url)=>changeStatus(url));
    $(document).on('truck-index-refresh',()=>load());
    function exportProgress(percent,text) {
        $('#export-progress-bar').css('width',percent==null?'100%':percent+'%').toggleClass('truck-export-working',percent==null);
        $('#export-progress-pct').text(percent==null?'Working…':Math.round(percent)+'%');$('#export-modal-status').text(text);
        if(percent!=null)$('#export-circle').css('stroke-dashoffset',213.6-(213.6*percent/100));
    }
    $('#truck-export').on('click',function(){
        if(exporting || loading)return;
        exporting=true;updateSelection();$('#export-progress-modal').removeClass('hidden');exportProgress(null,'Preparing filtered Excel records…');
        const params=new URLSearchParams(current.search);params.set('scope',$('#truck-export-scope').val());
        let nativeXhr;
        $.ajax({url:base+'/ajax/export?'+params.toString(),method:'POST',contentType:'application/json',data:JSON.stringify({ids:[...selected.keys()].map(Number)}),headers:csrf(),xhrFields:{responseType:'blob'},
            xhr:function(){const xhr=$.ajaxSettings.xhr();nativeXhr=xhr;xhr.addEventListener('progress',event=>{if(event.lengthComputable)exportProgress(event.loaded/event.total*100,'Downloading Excel file…');});return xhr;}})
            .done(function(blob,_,xhr){
                if(!(blob instanceof Blob) || blob.type.includes('text/html')){message('Export failed. Please sign in again if your session expired.',true);return;}
                const disposition=xhr.getResponseHeader('Content-Disposition')||'';const match=disposition.match(/filename="?([^";]+)"?/i);
                const anchor=document.createElement('a');const objectUrl=URL.createObjectURL(blob);anchor.href=objectUrl;anchor.download=match?match[1]:'truck_report.xlsx';document.body.appendChild(anchor);anchor.click();anchor.remove();window.setTimeout(()=>URL.revokeObjectURL(objectUrl),1000);exportProgress(100,'Download ready.');message('Excel export ready.');
            }).fail(async function(){let text='Unable to export records. Please try again.';try{const body=JSON.parse(await nativeXhr.response.text());text=body.message||body.detail||text;}catch(_){}message(text,true);})
            .always(function(){exporting=false;updateSelection();$('#export-progress-modal').addClass('hidden');});
    });
    window.addEventListener('popstate',()=>{const url=new URL(location.href);restoreFilters(url);load(url,'none',true);});
    load(current);
});
