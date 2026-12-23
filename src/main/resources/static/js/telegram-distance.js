(() => {
    const type = document.getElementById('notificationType');
    const panel = document.getElementById('distance-config');
    const language = document.getElementById('messageLanguage');
    const example = {
        plate: '3H-0134', previousKm: '1000', distanceKm: '500', currentKm: '1500',
        oilKm: '+3500', greaseKm: '-150'
    };
    const arrivalType = 'TRUCK_NO_PENDING';
    const garageType = 'TRUCK_MAINTENANCE';
    const tripType = 'TRUCK_DISTANCE_SYNC';
    const step = document.getElementById('workflow-step');
    const areas = ['messageTemplateKm', 'messageTemplateEn'].map(id => document.getElementById(id));
    const drafts = {
        [garageType]: [panel.dataset.garageKm, ''],
        [arrivalType]: [panel.dataset.km, panel.dataset.en],
        [tripType]: [panel.dataset.tripKm, panel.dataset.tripEn]
    };
    let previous = drafts[type.value] ? type.value : tripType;
    let previousLanguage = language.value;
    const form = type.closest('form');
    const previewNumber = document.getElementById('preview-reminder');
    const insertFields = document.getElementById('insert-reminder-fields');
    function withReminderFields(text) {
        if (!text.includes('{reminderNumber}')) text += '\n\n🔔 ជូនដំណឹងលើកទី {reminderNumber}';
        if (!text.includes('{sender}')) text += '\n👤 អ្នកជូនដំណឹង៖ {sender}';
        return text;
    }
    insertFields.addEventListener('click', () => {
        if (type.value === garageType) {
            const field = areas[0];
            let text = field.value.trim() || panel.dataset.garageKm;
            if (!text.includes('{reminderNumber}')) text += '\nលើកទី {reminderNumber}';
            if (!text.includes('{sender}')) text += '\n👤 អ្នកជូនដំណឹង៖ {sender}';
            field.value = text;
            field.focus();
            update();
            return;
        }
        const en = language.value === 'EN';
        const field = areas[en ? 1 : 0];
        field.value = withReminderFields(field.value.trim() || (en ? panel.dataset.en : panel.dataset.km));
        field.focus();
        update();
    });
    const result = document.getElementById('arrival-save-result');
    function previewWithPlate(text, values) {
        const preview = document.getElementById('distance-preview');
        preview.replaceChildren();
        text.split('\n').forEach((line, index) => {
            if (index) preview.append('\n');
            const content = document.createElement(line.includes('{sentAt}') ? 'em' : 'span');
            line.split('{plate}').forEach((part, i) => {
                if (i) {
                    const copy = document.createElement('button');
                    copy.type = 'button';
                    copy.title = 'Copy plate';
                    copy.className = 'font-mono underline text-blue-500';
                    copy.style.fontStyle = 'normal';
                    copy.textContent = values.plate;
                    copy.addEventListener('click', async () => {
                        try {
                            await navigator.clipboard.writeText(values.plate);
                            result.textContent = 'Plate copied.';
                        } catch {
                            const range = document.createRange();
                            range.selectNodeContents(copy);
                            const selection = window.getSelection();
                            selection.removeAllRanges();
                            selection.addRange(range);
                            result.textContent = 'Plate selected. Press Ctrl+C or ⌘C to copy.';
                        }
                    });
                    content.append(copy);
                }
                content.append(part.replace(/\{(\w+)\}/g, (whole,key) =>
                    Object.hasOwn(values,key) ? values[key] : whole));
            });
            preview.append(content);
        });
    }
    form.addEventListener('submit', async event => {
        if (type.value !== arrivalType && type.value !== garageType) return;
        event.preventDefault();
        const button = form.querySelector('[type=submit]');
        button.disabled = true;
        result.textContent = 'Saving…';
        try {
            const response = await fetch(form.action, {
                method: 'POST', body: new FormData(form), headers: {'X-Requested-With':'XMLHttpRequest'}
            });
            const data = await response.json();
            if (response.ok) form.action = '/telegram-settings/update/' + data.id;
            result.textContent = data.message || 'Check the bot and chat settings.';
        } catch {
            result.textContent = 'Save unconfirmed. Check your session and Telegram settings.';
        } finally { button.disabled = false; }
    });
    function update() {
        const arrival = type.value === arrivalType;
        const garage = type.value === garageType;
        panel.querySelector('[data-garage-only]').hidden = !garage;
        panel.querySelector('[data-language-picker]').hidden = garage;
        if (garage) {
            if (previous !== garageType) previousLanguage = language.value;
            language.value = 'KM';
        } else if (previous === garageType) language.value = previousLanguage;
        if (drafts[type.value] && type.value !== previous) {
            drafts[previous] = areas.map(area => area.value);
            areas.forEach((area, i) => { area.value = drafts[type.value][i]; });
            previous = type.value;
        }
        result.textContent = '';
        panel.querySelectorAll('[data-trip-only]').forEach(el => el.hidden = arrival || garage);
        panel.querySelector('[data-arrival-only]').hidden = !arrival;
        const selected = arrival ? step.value : 'arrival';
        panel.querySelector('[data-reminder-tools]').hidden = !garage && !(arrival && selected === 'arrival');
        panel.querySelector('[data-arrival-help]').hidden = !arrival || selected !== 'arrival';
        panel.querySelectorAll('[data-reply]').forEach(section => {
            section.hidden = section.dataset.reply !== selected;
            section.querySelectorAll('textarea').forEach(field => field.disabled = !arrival);
        });
        example.plate = arrival ? '3F-1488' : '3H-0134';
        example.heading = 'រថយន្ត៖ ' + example.plate;
        const en = language.value === 'EN';
        panel.querySelectorAll('[data-reminder-language]').forEach(section => {
            section.hidden = section.dataset.reminderLanguage !== language.value;
            if (section.hidden || type.value !== tripType) return;
            const field = section.querySelector('textarea');
            let text = (field.value.trim() || field.placeholder).replaceAll('📋 {url}', '').replaceAll('{url}', '').trim();
            if (!text.includes('{alerts}')) text += '\n\n{alerts}';
            const sample = {plate: '3B-5196', previousKm: '88119', distanceKm: '10',
                currentKm: '88129', oilKm: '+81', greaseKm: '-252'};
            const preview = document.getElementById('maintenance-reply-preview');
            function link(label, url) {
                const a = document.createElement('a');
                a.href = url;
                a.target = '_blank';
                a.rel = 'noopener noreferrer';
                a.className = 'text-blue-500 underline';
                a.textContent = label;
                return a;
            }
            preview.replaceChildren();
            text.split('{alerts}').forEach((part, i) => {
                if (i) preview.append('🔴 ', link(en ? 'Greasing' : 'បាញ់ខ្លាញ់', preview.dataset.grease),
                    en ? ' · Danger · overdue by 252 KM\n🟡 ' : ' · លើសគីឡូ 252 KM\n🟡 ',
                    link(en ? 'Engine oil change' : 'ប្ដូរប្រេងម៉ាស៊ីន', preview.dataset.oil),
                    en ? ' · Warning · 81 KM remaining' : ' · ជិតដល់គីឡូ · នៅសល់ 81 KM');
                preview.append(part.replace(/\{(\w+)\}/g, (whole, key) => Object.hasOwn(sample, key) ? sample[key] : whole));
            });
            preview.append('\n\nSent at: ' + new Date().toLocaleString('en-US', {
                timeZone: 'Asia/Phnom_Penh', month: 'short', day: '2-digit', year: 'numeric',
                hour: '2-digit', minute: '2-digit', hour12: true
            }).replace(' at ', ' ').replace(/(\d{4}), /, '$1 '));
        });
        Object.assign(example, {
            arrivalTime: selected === 'arrival' ? 'Thu, Dec 17 2026 08:30 PM' : '17 Dec 2026 20:30:00',
            fleet: en ? 'Big truck' : 'រថយន្តធំ', destination: 'Phnom Penh', destinationId: '17419',
            destinationTime: '17 Dec 2026 20:32:10', recordId: '17435', fuelTime: '17 Dec 2026 20:33:15',
            deductedTime: '17 Dec 2026 20:34:55', totalHours: '00:04:55'
        });
        example.url = language.value === 'EN' ? 'Open quick view ↗' : 'មើលព័ត៌មានលម្អិត ↗';
        panel.hidden = !garage && !arrival && type.value !== tripType;
        document.getElementById('chatId').required = !panel.hidden;
        panel.querySelectorAll('[data-language]').forEach(section => {
            const reply = section.closest('[data-reply]');
            section.hidden = section.dataset.language !== language.value || (reply?.dataset.reply || 'arrival') !== selected;
            if (section.hidden) return;
            const field = section.querySelector('textarea');
            let text = field.value.trim() || field.placeholder || (arrival ? (en ? panel.dataset.en : panel.dataset.km)
                : (en ? panel.dataset.tripEn : panel.dataset.tripKm));
            if (selected === 'deduction' && !text.includes('{totalHours}'))
                text += en ? '\n⏱️ Final total hours: {totalHours}' : '\n⏱️ ម៉ោងសរុប៖ {totalHours}';
            if (['fuel','deduction'].includes(selected) && !text.includes('{url}')) text += '\n\n🔗 {url}';
            if (garage || (arrival && selected === 'arrival')) {
                if (garage) text = field.value.trim() || panel.dataset.garageKm;
                const number = previewNumber.value;
                example.reminderNumber = (/^[1-9]\d*$/.test(number) ? number : '1').replace(/\d/g, d => '០១២៣៤៥៦៧៨៩'[d]);
                example.sender = panel.dataset.sender;
                insertFields.disabled = text.includes('{reminderNumber}') && text.includes('{sender}');
                if (garage) {
                    const values = {plate:'3E-4081', maintenanceType:'ប្ដូរប្រេងម៉ាស៊ីន',
                        arrivalTime:'23 Dec 2026, 12:04:01 AM', sentAt:'23 Dec 2026, 12:09:14 AM',
                        sender:example.sender, reminderNumber:example.reminderNumber};
                    previewWithPlate(text, values);
                    return;
                }
                text = withReminderFields(text);
            }
            const icon = arrival && (reply || !text.startsWith('🚚')) ? (reply?.dataset.icon || '🚚') + ' ' : '';
            const sent = new Date().toLocaleString('en-US', {
                    timeZone: 'Asia/Phnom_Penh', month: 'short', day: '2-digit', year: 'numeric',
                    hour: '2-digit', minute: '2-digit', hour12: true
                }).replace(' at ', ' ').replace(/(\d{4}), /, '$1 ');
            if (arrival) {
                const body = (icon + text).replaceAll('{heading}', 'រថយន្ត៖ {plate}');
                previewWithPlate(body, example);
                const footer = document.createElement('em');
                footer.textContent = (en ? 'Sent at: ' : '📨 ផ្ញើនៅ៖ ') + sent;
                document.getElementById('distance-preview').append('\n\n', footer);
                return;
            }
            document.getElementById('distance-preview').textContent =
                icon + text.replace(/\{(\w+)\}/g, (whole, key) => Object.hasOwn(example, key) ? example[key] : whole)
                + '\n\nSent at: ' + sent;
        });
    }
    type.addEventListener('change', update);
    language.addEventListener('change', update);
    step.addEventListener('change', update);
    panel.addEventListener('input', update);
    update();
})();
