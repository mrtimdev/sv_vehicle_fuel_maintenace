(() => {
    let checking = false;
    async function check() {
        if (checking) return;
        checking = true;
        try {
            const response = await fetch('/auth/session-status', { headers: { 'X-Requested-With': 'XMLHttpRequest' }, cache: 'no-store' });
            if (response.status === 401 || (response.redirected && new URL(response.url).pathname === '/auth/login')) {
                window.location.replace('/auth/login?expired=true');
            }
        } catch (_) { /* Retry after temporary network failures. */ }
        finally { checking = false; }
    }
    window.setInterval(check, 15000);
    window.addEventListener('focus', check);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) check(); });
})();
