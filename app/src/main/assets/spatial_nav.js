(function () {
    if (window.__tvSpatialNavInstalled) return;
    window.__tvSpatialNavInstalled = true;

    const STYLE_ID = '__tv_spatial_style';
    if (!document.getElementById(STYLE_ID)) {
        const style = document.createElement('style');
        style.id = STYLE_ID;
        style.textContent = `
            .__tv-spatial-focus {
                outline: 3px solid #38BDF8 !important;
                outline-offset: 2px !important;
                box-shadow: 0 0 0 5px rgba(56, 189, 248, 0.35) !important;
                border-radius: 4px !important;
                transition: outline 0.1s ease, box-shadow 0.1s ease !important;
            }
        `;
        (document.head || document.documentElement).appendChild(style);
    }

    const SELECTOR = [
        'a[href]',
        'button:not([disabled])',
        'input:not([type="hidden"]):not([disabled])',
        'select:not([disabled])',
        'textarea:not([disabled])',
        '[role="button"]',
        '[role="link"]',
        '[role="switch"]',
        '[role="checkbox"]',
        '[role="radio"]',
        '[role="tab"]',
        '[role="menuitem"]',
        '[tabindex]:not([tabindex="-1"])',
        'summary',
        'video'
    ].join(',');

    let currentEl = null;

    function isVisible(el) {
        if (!el || !el.isConnected) return false;
        const style = window.getComputedStyle(el);
        if (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity) === 0) {
            return false;
        }
        const rect = el.getBoundingClientRect();
        return rect.width > 4 && rect.height > 4;
    }

    function getCandidates() {
        const all = Array.from(document.querySelectorAll(SELECTOR));
        return all.filter(isVisible);
    }

    function setFocus(el) {
        if (currentEl && currentEl !== el) {
            currentEl.classList.remove('__tv-spatial-focus');
        }
        currentEl = el;
        if (!currentEl) return;
        currentEl.classList.add('__tv-spatial-focus');
        try {
            currentEl.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
        } catch (_) {
            currentEl.scrollIntoView(false);
        }
    }

    function getCenter(rect) {
        return {
            x: rect.left + rect.width / 2,
            y: rect.top + rect.height / 2
        };
    }

    function move(direction) {
        const candidates = getCandidates();
        if (candidates.length === 0) {
            scrollFallback(direction);
            return 'scrolled';
        }

        if (!currentEl || !isVisible(currentEl)) {
            const firstInView = candidates.find(el => {
                const r = el.getBoundingClientRect();
                return r.top >= 0 && r.bottom <= window.innerHeight;
            }) || candidates[0];
            setFocus(firstInView);
            return 'focused';
        }

        const curRect = currentEl.getBoundingClientRect();
        const curCenter = getCenter(curRect);

        let bestEl = null;
        let bestScore = Infinity;

        for (const el of candidates) {
            if (el === currentEl) continue;
            const rect = el.getBoundingClientRect();
            const center = getCenter(rect);
            const dx = center.x - curCenter.x;
            const dy = center.y - curCenter.y;

            let valid = false;
            let primaryDist = 0;
            let secondaryDist = 0;

            if (direction === 'up' && dy < -6) {
                valid = true;
                primaryDist = -dy;
                secondaryDist = Math.abs(dx);
            } else if (direction === 'down' && dy > 6) {
                valid = true;
                primaryDist = dy;
                secondaryDist = Math.abs(dx);
            } else if (direction === 'left' && dx < -6) {
                valid = true;
                primaryDist = -dx;
                secondaryDist = Math.abs(dy);
            } else if (direction === 'right' && dx > 6) {
                valid = true;
                primaryDist = dx;
                secondaryDist = Math.abs(dy);
            }

            if (!valid) continue;

            const score = primaryDist + secondaryDist * 2.5;
            if (score < bestScore) {
                bestScore = score;
                bestEl = el;
            }
        }

        if (bestEl) {
            setFocus(bestEl);
            return 'moved';
        } else {
            scrollFallback(direction);
            return 'scrolled';
        }
    }

    function scrollFallback(direction) {
        const step = Math.round(window.innerHeight * 0.45);
        if (direction === 'down') window.scrollBy({ top: step, behavior: 'smooth' });
        else if (direction === 'up') window.scrollBy({ top: -step, behavior: 'smooth' });
        else if (direction === 'right') window.scrollBy({ left: 260, behavior: 'smooth' });
        else if (direction === 'left') window.scrollBy({ left: -260, behavior: 'smooth' });
    }

    function activate() {
        if (!currentEl || !isVisible(currentEl)) {
            move('down');
            return 'focused';
        }

        const tag = currentEl.tagName.toLowerCase();
        const role = (currentEl.getAttribute('role') || '').toLowerCase();

        if (tag === 'video') {
            if (currentEl.paused) currentEl.play();
            else currentEl.pause();
            return 'video_toggled';
        }

        if (tag === 'input') {
            const type = (currentEl.type || 'text').toLowerCase();
            if (type === 'checkbox' || type === 'radio') {
                currentEl.click();
                return 'toggled';
            }
            currentEl.focus();
            currentEl.click();
            return 'input_focused';
        }

        if (tag === 'textarea' || tag === 'select') {
            currentEl.focus();
            currentEl.click();
            return 'input_focused';
        }

        if (role === 'switch' || role === 'checkbox') {
            currentEl.click();
            return 'toggled';
        }

        currentEl.focus();
        currentEl.click();
        return 'clicked';
    }

    function toggleMedia() {
        const video = document.querySelector('video');
        if (video) {
            if (video.paused) video.play();
            else video.pause();
            return 'media_toggled';
        }
        return activate();
    }

    function setNativeValue(el, value) {
        const proto = Object.getPrototypeOf(el);
        const descriptor = Object.getOwnPropertyDescriptor(proto, 'value')
            || Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
        if (descriptor && descriptor.set) {
            descriptor.set.call(el, value);
        } else {
            el.value = value;
        }
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
    }

    function autoFillCredentials(username, password, autoSubmit) {
        const inputs = Array.from(document.querySelectorAll('input')).filter(isVisible);
        const passInput = inputs.find(i => (i.type || '').toLowerCase() === 'password');
        let userInput = inputs.find(i => {
            const t = (i.type || '').toLowerCase();
            const n = ((i.name || '') + ' ' + (i.id || '') + ' ' + (i.placeholder || '') + ' ' + (i.autocomplete || '')).toLowerCase();
            return t === 'email' || (t === 'text' && /(user|email|login|phone|account|id)/.test(n));
        });

        if (!userInput && passInput) {
            const idx = inputs.indexOf(passInput);
            if (idx > 0) userInput = inputs[idx - 1];
        }

        let filled = 0;
        if (userInput && username) {
            userInput.focus();
            setNativeValue(userInput, username);
            filled++;
        }
        if (passInput && password) {
            passInput.focus();
            setNativeValue(passInput, password);
            filled++;
        }

        if (autoSubmit && filled > 0) {
            const form = (passInput && passInput.form) || (userInput && userInput.form);
            const submitBtn = (form && form.querySelector('button[type="submit"], input[type="submit"], button:not([type])'))
                || document.querySelector('button[type="submit"], input[type="submit"]');
            if (submitBtn) {
                setTimeout(() => submitBtn.click(), 250);
            } else if (form) {
                setTimeout(() => form.submit(), 250);
            }
        }
        return filled > 0 ? 'filled_' + filled : 'no_fields_found';
    }

    function clearHighlight() {
        if (currentEl) {
            currentEl.classList.remove('__tv-spatial-focus');
        }
    }

    window.__tvSpatialNav = {
        move,
        activate,
        toggleMedia,
        autoFillCredentials,
        clearHighlight
    };
})();
