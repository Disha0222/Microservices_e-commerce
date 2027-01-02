function resolveApiBase() {
    const param = new URLSearchParams(window.location.search).get('api');
    if (param) return param.trim().replace(/\/+$/, '');
    const { hostname, port, origin } = window.location;
    if (hostname && !hostname.endsWith('github.io') && (!port || port === '80' || port === '443')) {
        return origin;
    }
    return 'http://localhost:8080';
}

const state = {
    apiBase: resolveApiBase(),
    token: localStorage.getItem('shopmesh_token') || '',
    user: JSON.parse(localStorage.getItem('shopmesh_user') || 'null'),
    cart: JSON.parse(localStorage.getItem('shopmesh_cart') || '[]'),
    addresses: [],
    selectedCheckoutAddressId: null,
    editingAddressId: null,
    cartStep: 'cart',
    paymentMethod: 'UPI_COLLECT',
    upiIntent: null,
    checkoutShippingAddress: '',
    pendingCheckout: false,
    authMode: 'login',
    products: [],
    productCache: {}
};

const els = {
    accountMenuWrap: document.getElementById('accountMenuWrap'),
    accountMenuBtn: document.getElementById('accountMenuBtn'),
    accountBtnLabel: document.getElementById('accountBtnLabel'),
    accountDropdown: document.getElementById('accountDropdown'),
    headerLocationBtn: document.getElementById('headerLocationBtn'),
    headerLocationText: document.getElementById('headerLocationText'),
    cartCount: document.getElementById('cartCount'),
    toast: document.getElementById('toastBanner'),
    productGrid: document.getElementById('productGrid'),
    aiFilterChips: document.getElementById('aiFilterChips'),
    ordersList: document.getElementById('ordersList'),
    adminDeliveriesList: document.getElementById('adminDeliveriesList')
};

function esc(value) {
    return String(value ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

function showToast(msg, isError = false) {
    els.toast.textContent = msg;
    els.toast.classList.remove('hidden', 'error');
    if (isError) els.toast.classList.add('error');
    setTimeout(() => els.toast.classList.add('hidden'), 4500);
}

async function apiFetch(path, options = {}) {
    const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
    if (state.apiBase.includes('ngrok')) {
        headers['ngrok-skip-browser-warning'] = '1';
    }
    const sentToken = Boolean(state.token && !options.skipAuth);
    if (sentToken) {
        headers['Authorization'] = `Bearer ${state.token}`;
    }
    const res = await fetch(`${state.apiBase}${path}`, { ...options, headers });
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) {
        if (res.status === 401 && sentToken) {
            clearSession();
        }
        const err = new Error(data?.message || `HTTP ${res.status}`);
        err.status = res.status;
        throw err;
    }
    return data;
}

let accountHoverTimer = null;
let openedByHoverAt = 0;

function setAccountMenuOpen(isOpen) {
    els.accountMenuWrap.classList.toggle('open', isOpen);
    els.accountDropdown.classList.toggle('hidden', !isOpen);
    els.accountMenuBtn.setAttribute('aria-expanded', String(isOpen));
}

els.accountMenuWrap.addEventListener('mouseenter', () => {
    clearTimeout(accountHoverTimer);
    if (!els.accountMenuWrap.classList.contains('open')) {
        openedByHoverAt = Date.now();
        setAccountMenuOpen(true);
    }
});

els.accountMenuWrap.addEventListener('mouseleave', () => {
    accountHoverTimer = setTimeout(() => setAccountMenuOpen(false), 180);
});

els.accountMenuBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    const isOpen = els.accountMenuWrap.classList.contains('open');
    if (isOpen && Date.now() - openedByHoverAt < 300) {
        return;
    }
    setAccountMenuOpen(!isOpen);
});

document.addEventListener('click', (e) => {
    if (!els.accountMenuWrap.contains(e.target)) {
        setAccountMenuOpen(false);
    }
});

document.getElementById('brandHomeBtn').onclick = () => switchTab('catalog');
els.headerLocationBtn.onclick = () => switchTab('addresses');

function renderHeaderLocation() {
    if (state.token && state.addresses.length) {
        const preferred = state.addresses.find(a => a.id === state.selectedCheckoutAddressId)
            || state.addresses.find(a => a.isDefault)
            || state.addresses[0];
        const summary = `Deliver to ${preferred.addressLine1}, ${preferred.city} - ${preferred.postalCode}`;
        els.headerLocationText.textContent = summary;
        els.headerLocationBtn.title = preferred.formattedAddress || summary;
    } else {
        els.headerLocationText.textContent = 'Select delivery address';
        els.headerLocationBtn.title = 'Choose or add your delivery address';
    }
}

function renderAuthArea() {
    const isLoggedIn = Boolean(state.user && state.token);
    const activeTab = document.querySelector('.tab-panel:not(.hidden)')?.id?.replace('tab-', '') || 'catalog';

    if (isLoggedIn) {
        const firstName = state.user.name.trim().split(/\s+/)[0] || state.user.name;
        els.accountBtnLabel.textContent = firstName;
        els.accountDropdown.innerHTML = `
            <div class="account-dropdown-head">
                <div class="account-dropdown-head-row">
                    <strong>${esc(state.user.name)}</strong>
                    <span class="chip">${esc(state.user.role)}</span>
                </div>
                <span class="stock">${esc(state.user.email)}</span>
            </div>
            <div class="account-divider"></div>
            <button type="button" class="account-menu-item tab-btn ${activeTab === 'addresses' ? 'active' : ''}" data-tab="addresses">
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21z"/><circle cx="12" cy="9.5" r="2.5"/></svg>
                <span>My Addresses</span>
            </button>
            <button type="button" class="account-menu-item tab-btn ${activeTab === 'orders' ? 'active' : ''}" data-tab="orders">
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 8l-9-5-9 5 9 5 9-5z"/><path d="M3 8v8l9 5 9-5V8"/></svg>
                <span>Orders &amp; Delivery</span>
            </button>
            ${state.user.role === 'ADMIN' ? `
                <button type="button" class="account-menu-item tab-btn ${activeTab === 'admin' ? 'active' : ''}" data-tab="admin" id="adminTabBtn">
                    <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.85 1 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>
                    <span>Admin Console</span>
                </button>
            ` : ''}
            <div class="account-divider"></div>
            <button type="button" class="account-menu-item danger" id="logoutBtn">
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
                <span>Logout</span>
            </button>
        `;
        document.getElementById('logoutBtn').onclick = () => {
            setAccountMenuOpen(false);
            clearSession();
            switchTab('catalog');
            showToast('Logged out');
        };
    } else {
        els.accountBtnLabel.textContent = 'Login';
        els.accountDropdown.innerHTML = `
            <div class="account-dropdown-head">
                <div class="account-dropdown-head-row">
                    <span>New customer?</span>
                    <button type="button" class="inline-link-btn" id="dropdownRegisterBtn">Sign Up</button>
                </div>
                <button type="button" class="btn btn-primary account-signin-btn" id="dropdownLoginBtn">Sign In / Login</button>
            </div>
            <div class="account-divider"></div>
            <button type="button" class="account-menu-item tab-btn ${activeTab === 'addresses' ? 'active' : ''}" data-tab="addresses">
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21z"/><circle cx="12" cy="9.5" r="2.5"/></svg>
                <span>My Addresses</span>
            </button>
            <button type="button" class="account-menu-item tab-btn ${activeTab === 'orders' ? 'active' : ''}" data-tab="orders">
                <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 8l-9-5-9 5 9 5 9-5z"/><path d="M3 8v8l9 5 9-5V8"/></svg>
                <span>Orders &amp; Delivery</span>
            </button>
        `;
        document.getElementById('dropdownLoginBtn').onclick = () => {
            setAccountMenuOpen(false);
            openAuthModal('login');
        };
        document.getElementById('dropdownRegisterBtn').onclick = () => {
            setAccountMenuOpen(false);
            openAuthModal('register');
        };
    }

    els.accountDropdown.querySelectorAll('.tab-btn').forEach(btn => {
        btn.addEventListener('click', () => {
            setAccountMenuOpen(false);
            switchTab(btn.dataset.tab);
        });
    });
    renderHeaderLocation();
}

function renderCartBadge() {
    const totalQty = state.cart.reduce((sum, item) => sum + item.quantity, 0);
    els.cartCount.textContent = String(totalQty);
    localStorage.setItem('shopmesh_cart', JSON.stringify(state.cart));
}

function switchTab(tabName) {
    document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.classList.toggle('active', btn.dataset.tab === tabName);
    });
    document.querySelectorAll('.tab-panel').forEach(panel => {
        panel.classList.toggle('hidden', panel.id !== `tab-${tabName}`);
    });
    setAccountMenuOpen(false);
    if (tabName === 'orders') loadOrders();
    if (tabName === 'addresses') loadAddressesTab();
    if (tabName === 'admin') loadAdminDeliveries();
}

document.querySelectorAll('header .tab-btn').forEach(btn => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
});

function cacheProducts(list = []) {
    list.forEach(p => {
        if (p && p.id != null) {
            state.productCache[p.id] = p;
        }
    });
}

async function loadProducts(params = {}) {
    const qs = new URLSearchParams();
    if (params.q) qs.set('q', params.q);
    if (params.category) qs.set('category', params.category);
    if (params.minPrice) qs.set('minPrice', params.minPrice);
    if (params.maxPrice) qs.set('maxPrice', params.maxPrice);
    qs.set('size', '24');
    try {
        const data = await apiFetch(`/api/products?${qs.toString()}`, { skipAuth: true });
        state.products = data.items || [];
        cacheProducts(state.products);
        renderProducts(state.products);
    } catch (err) {
        els.productGrid.innerHTML = `<div class="card">Unable to load products from ${esc(state.apiBase)}: ${esc(err.message)}</div>`;
    }
}

function renderProducts(products) {
    if (!products.length) {
        els.productGrid.innerHTML = `<div class="card">No products matched your criteria.</div>`;
        return;
    }
    els.productGrid.innerHTML = products.map(p => `
        <article class="product-card">
            <img src="${esc(p.imageUrl || 'https://via.placeholder.com/400x220?text=ShopMesh')}" alt="${esc(p.name)}" />
            <div class="product-body">
                <span class="chip">${esc(p.category)}</span>
                <h3>${esc(p.name)}</h3>
                <p class="product-desc">${esc(p.description)}</p>
                <div class="product-meta">
                    <span class="price">₹${Number(p.price).toFixed(2)}</span>
                    <span class="stock">${p.stock > 0 ? `${p.stock} in stock` : 'Out of stock'}</span>
                </div>
                <button class="btn btn-primary" ${p.stock <= 0 ? 'disabled' : ''} onclick="addToCart(${Number(p.id)})">
                    ${p.stock > 0 ? 'Add to Cart' : 'Unavailable'}
                </button>
            </div>
        </article>
    `).join('');
}

window.addToCart = (productId) => {
    const product = state.products.find(p => p.id === productId) || state.productCache[productId];
    if (!product) return;
    const existing = state.cart.find(c => c.productId === productId);
    if (existing) {
        existing.quantity += 1;
        existing.name = product.name;
        existing.category = product.category;
        existing.description = product.description;
        existing.imageUrl = product.imageUrl;
        existing.price = Number(product.price);
    } else {
        state.cart.push({
            productId,
            name: product.name,
            category: product.category,
            description: product.description,
            imageUrl: product.imageUrl,
            price: Number(product.price),
            quantity: 1
        });
    }
    renderCartBadge();
    showToast(`Added ${product.name} to cart`);
};

document.getElementById('aiSearchForm').onsubmit = async (e) => {
    e.preventDefault();
    const query = document.getElementById('aiSearchInput').value.trim();
    if (!query) return;
    try {
        const res = await apiFetch('/api/ai/search', {
            method: 'POST',
            body: JSON.stringify({ query })
        });
        state.products = res.products || [];
        cacheProducts(state.products);
        renderProducts(state.products);
        const f = res.appliedFilters || {};
        els.aiFilterChips.innerHTML = [
            f.category ? `<span class="chip">Category: ${f.category}</span>` : '',
            f.minPrice != null ? `<span class="chip">Min: ₹${f.minPrice}</span>` : '',
            f.maxPrice != null ? `<span class="chip">Max: ₹${f.maxPrice}</span>` : '',
            ...(f.keywords || []).map(k => `<span class="chip">Keyword: ${k}</span>`),
            `<span class="chip">Provider: ${res.provider}</span>`
        ].join('');
        els.aiFilterChips.classList.remove('hidden');
    } catch (err) {
        showToast(err.message, true);
    }
};

document.getElementById('filterForm').onsubmit = (e) => {
    e.preventDefault();
    els.aiFilterChips.classList.add('hidden');
    loadProducts({
        q: document.getElementById('filterQ').value.trim(),
        category: document.getElementById('filterCategory').value,
        minPrice: document.getElementById('filterMinPrice').value,
        maxPrice: document.getElementById('filterMaxPrice').value
    });
};

document.getElementById('resetCatalogBtn').onclick = () => {
    document.getElementById('aiSearchInput').value = '';
    document.getElementById('filterForm').reset();
    els.aiFilterChips.classList.add('hidden');
    loadProducts();
};

// Auth modal
const authModal = document.getElementById('authModal');
const authErrorEl = document.getElementById('authError');
const switchLoginBtn = document.getElementById('switchLoginBtn');
const switchRegisterBtn = document.getElementById('switchRegisterBtn');
const authNameInput = document.getElementById('authName');
const authEmailInput = document.getElementById('authEmail');
const authPasswordInput = document.getElementById('authPassword');
const authNameErrorEl = document.getElementById('authNameError');
const authEmailErrorEl = document.getElementById('authEmailError');
const authPasswordErrorEl = document.getElementById('authPasswordError');
const passwordRulesHintEl = document.getElementById('passwordRulesHint');

const STRICT_EMAIL_RE = /^[A-Za-z0-9](?:[A-Za-z0-9._%+-]{0,62}[A-Za-z0-9])?@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\.[A-Za-z]{2,10}$/;
const EMAIL_TYPO_DOMAINS = {
    'gmai.com': 'gmail.com', 'gmial.com': 'gmail.com', 'gamil.com': 'gmail.com', 'gnail.com': 'gmail.com', 'gmail.co': 'gmail.com',
    'hotmal.com': 'hotmail.com', 'hotmial.com': 'hotmail.com', 'hotnail.com': 'hotmail.com',
    'yaho.com': 'yahoo.com', 'yahooo.com': 'yahoo.com',
    'outlok.com': 'outlook.com', 'outllok.com': 'outlook.com'
};
const DISPOSABLE_DOMAINS = new Set([
    'mailinator.com', 'tempmail.com', '10minutemail.com', 'guerrillamail.com', 'yopmail.com', 'throwawaymail.com'
]);

function setFieldError(inputEl, errorEl, message) {
    if (message) {
        errorEl.textContent = message;
        errorEl.classList.remove('hidden');
        inputEl.classList.add('input-invalid');
    } else {
        errorEl.textContent = '';
        errorEl.classList.add('hidden');
        inputEl.classList.remove('input-invalid');
    }
}

function validateEmailAddress(email) {
    if (!email) return 'Email address is required.';
    if (!STRICT_EMAIL_RE.test(email)) {
        return 'Invalid email addressing format. Please enter a valid address (e.g. name@gmail.com, name@hotmail.com, name@outlook.com).';
    }
    const domain = email.split('@')[1].toLowerCase();
    if (EMAIL_TYPO_DOMAINS[domain]) {
        return `Email domain '${domain}' looks misspelled. Did you mean '${EMAIL_TYPO_DOMAINS[domain]}'?`;
    }
    if (DISPOSABLE_DOMAINS.has(domain)) {
        return `Disposable domain '${domain}' is not allowed. Use Gmail, Hotmail, Outlook, or another valid email provider.`;
    }
    return '';
}

function validatePasswordFormat(password, isRegister) {
    if (!password) return 'Password is required.';
    if (!isRegister) {
        if (password.length < 8) {
            return 'Password must be at least 8 characters (including 1 uppercase letter, 1 lowercase letter, 1 number, and 1 special character).';
        }
        return '';
    }
    const missing = [];
    if (password.length < 8 || password.length > 72) missing.push('8-72 characters');
    if (/\s/.test(password)) missing.push('no spaces');
    if (!/[A-Z]/.test(password)) missing.push('1 uppercase letter (A-Z)');
    if (!/[a-z]/.test(password)) missing.push('1 lowercase letter (a-z)');
    if (!/[0-9]/.test(password)) missing.push('1 number (0-9)');
    if (!/[^A-Za-z0-9\s]/.test(password)) missing.push('1 special character (e.g. @, #, $, !)');
    return missing.length ? `Password must contain: ${missing.join(', ')}.` : '';
}

function clearSession() {
    state.token = '';
    state.user = null;
    state.addresses = [];
    state.selectedCheckoutAddressId = null;
    state.editingAddressId = null;
    state.cartStep = 'cart';
    state.upiIntent = null;
    state.checkoutShippingAddress = '';
    state.pendingCheckout = false;
    localStorage.removeItem('shopmesh_token');
    localStorage.removeItem('shopmesh_user');
    resetAddressForm('addrBook');
    resetAddressForm('checkoutAddr');
    renderAuthArea();
    renderAddressesTab();
    if (!cartModal.classList.contains('hidden')) {
        openCartDrawer('cart');
    }
}

function showAuthError(message, offerRegister = false) {
    authErrorEl.innerHTML = esc(message) + (offerRegister
        ? ' <button type="button" class="inline-link-btn" id="switchToRegisterInline">Register now</button>'
        : '');
    authErrorEl.classList.remove('hidden');
    if (offerRegister) {
        const btn = document.getElementById('switchToRegisterInline');
        if (btn) {
            btn.onclick = () => openAuthModal('register');
        }
    }
}

function clearAuthError() {
    authErrorEl.textContent = '';
    authErrorEl.classList.add('hidden');
    setFieldError(authNameInput, authNameErrorEl, '');
    setFieldError(authEmailInput, authEmailErrorEl, '');
    setFieldError(authPasswordInput, authPasswordErrorEl, '');
}

function openAuthModal(mode) {
    state.authMode = mode;
    const isRegister = mode === 'register';
    document.getElementById('authModalTitle').textContent = isRegister ? 'Create Customer Account' : 'Sign In to ShopMesh';
    document.getElementById('nameFieldWrap').classList.toggle('hidden', !isRegister);
    passwordRulesHintEl.classList.toggle('hidden', !isRegister);
    authNameInput.required = isRegister;
    document.getElementById('authSubmitBtn').textContent = isRegister ? 'Register' : 'Login';
    switchLoginBtn.className = `btn btn-sm ${isRegister ? 'btn-secondary' : 'btn-primary'}`;
    switchRegisterBtn.className = `btn btn-sm ${isRegister ? 'btn-primary' : 'btn-secondary'}`;
    clearAuthError();
    authModal.classList.remove('hidden');
}
document.getElementById('closeAuthModalBtn').onclick = () => {
    state.pendingCheckout = false;
    clearAuthError();
    authModal.classList.add('hidden');
};
switchLoginBtn.onclick = () => openAuthModal('login');
switchRegisterBtn.onclick = () => openAuthModal('register');

document.getElementById('authForm').onsubmit = async (e) => {
    e.preventDefault();
    clearAuthError();
    const isRegister = state.authMode === 'register';
    const email = authEmailInput.value.trim();
    const password = authPasswordInput.value;
    const name = authNameInput.value.trim();

    let hasError = false;
    if (isRegister && name.length < 2) {
        setFieldError(authNameInput, authNameErrorEl, 'Full name must be at least 2 characters.');
        hasError = true;
    }
    const emailErr = validateEmailAddress(email);
    if (emailErr) {
        setFieldError(authEmailInput, authEmailErrorEl, emailErr);
        hasError = true;
    }
    const passErr = validatePasswordFormat(password, isRegister);
    if (passErr) {
        setFieldError(authPasswordInput, authPasswordErrorEl, passErr);
        hasError = true;
    }
    if (hasError) {
        showAuthError('Please fix the highlighted email/password errors below.');
        return;
    }

    try {
        const path = isRegister ? '/api/auth/register' : '/api/auth/login';
        const payload = isRegister ? { name, email, password } : { email, password };
        const res = await apiFetch(path, { method: 'POST', body: JSON.stringify(payload) });
        state.token = res.token;
        state.user = res.user;
        localStorage.setItem('shopmesh_token', state.token);
        localStorage.setItem('shopmesh_user', JSON.stringify(state.user));
        authModal.classList.add('hidden');
        document.getElementById('authForm').reset();
        renderAuthArea();
        showToast(`Welcome, ${state.user.name}!`);
        await fetchMyAddresses();
        renderAddressesTab();
        if (state.pendingCheckout && state.cart.length) {
            state.pendingCheckout = false;
            await openCartDrawer('address');
        }
    } catch (err) {
        const notRegistered = !isRegister && (err.status === 404 || /not registered/i.test(err.message));
        if (/email/i.test(err.message)) {
            setFieldError(authEmailInput, authEmailErrorEl, err.message);
        } else if (/password/i.test(err.message)) {
            setFieldError(authPasswordInput, authPasswordErrorEl, err.message);
        }
        showAuthError(err.message, notRegistered);
    }
};

async function validateStoredSession() {
    if (!state.token) return;
    try {
        const me = await apiFetch('/api/users/me');
        state.user = me;
        localStorage.setItem('shopmesh_user', JSON.stringify(me));
        renderAuthArea();
        await fetchMyAddresses();
        renderAddressesTab();
    } catch {
        clearSession();
    }
}

// Reusable shipping address form & validation helpers
const PHONE_RE = /^[+]?[0-9\s-]{7,15}$/;
const POSTAL_RE = /^[A-Za-z0-9\s-]{4,12}$/;

function renderAddressFieldsHtml(prefix) {
    return `
        <div class="two-col">
            <label>Address Label (Optional)
                <input id="${prefix}Label" maxlength="40" placeholder="e.g. Home, Work" />
                <span id="${prefix}LabelError" class="field-error hidden"></span>
            </label>
            <label>Recipient Full Name *
                <input id="${prefix}FullName" required maxlength="120" placeholder="Enter receiver's full name" />
                <span id="${prefix}FullNameError" class="field-error hidden"></span>
            </label>
        </div>
        <label>Mobile / Phone Number *
            <input id="${prefix}Phone" type="tel" required maxlength="20" placeholder="e.g. 9876543210" />
            <span id="${prefix}PhoneError" class="field-error hidden"></span>
        </label>
        <label>House / Flat No., Building, Street *
            <input id="${prefix}Line1" required maxlength="200" placeholder="Enter street, flat, or house address" />
            <span id="${prefix}Line1Error" class="field-error hidden"></span>
        </label>
        <label>Landmark / Area (Optional)
            <input id="${prefix}Line2" maxlength="150" placeholder="Nearby landmark, locality, or floor" />
            <span id="${prefix}Line2Error" class="field-error hidden"></span>
        </label>
        <div class="two-col">
            <label>City *
                <input id="${prefix}City" required maxlength="80" placeholder="Enter city" />
                <span id="${prefix}CityError" class="field-error hidden"></span>
            </label>
            <label>State *
                <input id="${prefix}State" required maxlength="80" placeholder="Enter state" />
                <span id="${prefix}StateError" class="field-error hidden"></span>
            </label>
        </div>
        <div class="two-col">
            <label>PIN / Postal Code *
                <input id="${prefix}PostalCode" required maxlength="20" placeholder="e.g. 411001" />
                <span id="${prefix}PostalCodeError" class="field-error hidden"></span>
            </label>
            <label>Country *
                <input id="${prefix}Country" required maxlength="80" placeholder="Enter country" />
                <span id="${prefix}CountryError" class="field-error hidden"></span>
            </label>
        </div>
    `;
}

document.getElementById('addressBookFields').innerHTML = renderAddressFieldsHtml('addrBook');
document.getElementById('checkoutAddressFields').innerHTML = renderAddressFieldsHtml('checkoutAddr');

function clearAddressFieldErrors(prefix) {
    ['Label', 'FullName', 'Phone', 'Line1', 'Line2', 'City', 'State', 'PostalCode', 'Country'].forEach(field => {
        const inputEl = document.getElementById(`${prefix}${field}`);
        const errEl = document.getElementById(`${prefix}${field}Error`);
        if (inputEl && errEl) setFieldError(inputEl, errEl, '');
    });
}

function resetAddressForm(prefix) {
    clearAddressFieldErrors(prefix);
    ['Label', 'FullName', 'Phone', 'Line1', 'Line2', 'City', 'State', 'PostalCode', 'Country'].forEach(field => {
        const inputEl = document.getElementById(`${prefix}${field}`);
        if (inputEl) inputEl.value = '';
    });
    if (prefix === 'addrBook') {
        const defCheck = document.getElementById('addrBookIsDefault');
        if (defCheck) defCheck.checked = false;
    }
}

function populateAddressBookForm(addr) {
    clearAddressFieldErrors('addrBook');
    document.getElementById('addrBookLabel').value = addr.label || '';
    document.getElementById('addrBookFullName').value = addr.fullName || '';
    document.getElementById('addrBookPhone').value = addr.phone || '';
    document.getElementById('addrBookLine1').value = addr.addressLine1 || '';
    document.getElementById('addrBookLine2').value = addr.addressLine2 || '';
    document.getElementById('addrBookCity').value = addr.city || '';
    document.getElementById('addrBookState').value = addr.state || '';
    document.getElementById('addrBookPostalCode').value = addr.postalCode || '';
    document.getElementById('addrBookCountry').value = addr.country || '';
    document.getElementById('addrBookIsDefault').checked = Boolean(addr.isDefault);
}

function readAndValidateAddressForm(prefix, isDefault = false) {
    clearAddressFieldErrors(prefix);
    const getVal = (field) => document.getElementById(`${prefix}${field}`).value.trim();
    const fail = (field, msg) => {
        setFieldError(document.getElementById(`${prefix}${field}`), document.getElementById(`${prefix}${field}Error`), msg);
        return true;
    };

    const label = getVal('Label');
    const fullName = getVal('FullName');
    const phone = getVal('Phone');
    const addressLine1 = getVal('Line1');
    const addressLine2 = getVal('Line2');
    const city = getVal('City');
    const stateVal = getVal('State');
    const postalCode = getVal('PostalCode');
    const country = getVal('Country');

    let hasError = false;
    if (label.length > 40) hasError = fail('Label', 'Label must be at most 40 characters.');
    if (fullName.length < 2) hasError = fail('FullName', 'Enter recipient full name (at least 2 characters).');
    if (!PHONE_RE.test(phone)) hasError = fail('Phone', 'Enter a valid phone number (7 to 15 digits).');
    if (addressLine1.length < 5) hasError = fail('Line1', 'Enter complete street / house address (at least 5 characters).');
    if (city.length < 2) hasError = fail('City', 'Enter a valid city name.');
    if (stateVal.length < 2) hasError = fail('State', 'Enter a valid state name.');
    if (!POSTAL_RE.test(postalCode)) hasError = fail('PostalCode', 'Enter a valid PIN / postal code (4 to 12 characters).');
    if (country.length < 2) hasError = fail('Country', 'Enter a valid country name.');

    if (hasError) return null;

    return {
        label: label || 'Home',
        fullName,
        phone,
        addressLine1,
        addressLine2: addressLine2 || null,
        city,
        state: stateVal,
        postalCode,
        country,
        isDefault
    };
}

function formatAddressString(payload) {
    const parts = [`${payload.fullName} (${payload.phone})`, payload.addressLine1];
    if (payload.addressLine2) parts.push(payload.addressLine2);
    parts.push(`${payload.city}, ${payload.state} - ${payload.postalCode}`);
    parts.push(payload.country);
    return parts.join(', ');
}

async function fetchMyAddresses() {
    if (!state.token) {
        state.addresses = [];
        state.selectedCheckoutAddressId = null;
        renderHeaderLocation();
        return [];
    }
    try {
        state.addresses = await apiFetch('/api/users/me/addresses');
        if (!state.addresses.some(a => a.id === state.selectedCheckoutAddressId)) {
            const def = state.addresses.find(a => a.isDefault) || state.addresses[0];
            state.selectedCheckoutAddressId = def ? def.id : null;
        }
    } catch {
        state.addresses = [];
    }
    renderHeaderLocation();
    return state.addresses;
}

// Addresses Page (#tab-addresses)
document.getElementById('addressesSignInBtn').onclick = () => openAuthModal('login');
document.getElementById('addressesRegisterBtn').onclick = () => openAuthModal('register');
document.getElementById('refreshAddressesBtn').onclick = loadAddressesTab;
document.getElementById('cancelEditAddressBtn').onclick = () => {
    state.editingAddressId = null;
    resetAddressForm('addrBook');
    renderAddressesTab();
};

async function loadAddressesTab() {
    if (state.token) {
        await fetchMyAddresses();
    }
    renderAddressesTab();
}

function renderAddressesTab() {
    const isLoggedIn = Boolean(state.token && state.user);
    document.getElementById('addressesLockedCard').classList.toggle('hidden', isLoggedIn);
    document.getElementById('addressesWorkspace').classList.toggle('hidden', !isLoggedIn);
    document.getElementById('refreshAddressesBtn').classList.toggle('hidden', !isLoggedIn);
    if (!isLoggedIn) return;

    const editing = state.editingAddressId != null;
    document.getElementById('addressBookFormTitle').textContent = editing ? 'Edit Shipping Address' : 'Add Shipping Address';
    document.getElementById('saveAddressBookBtn').textContent = editing ? 'Update Shipping Address' : 'Save Shipping Address';
    document.getElementById('cancelEditAddressBtn').classList.toggle('hidden', !editing);

    const listEl = document.getElementById('addressBookList');
    if (!state.addresses.length) {
        listEl.innerHTML = '<div class="cart-empty">No shipping addresses saved yet. Enter your delivery address using the form on the left.</div>';
        return;
    }

    listEl.innerHTML = state.addresses.map(a => `
        <article class="address-card">
            <div class="order-top">
                <div class="nav-actions">
                    <strong>${esc(a.fullName)}</strong>
                    <span class="chip">${esc(a.label || 'Home')}</span>
                    ${a.isDefault ? '<span class="badge badge-delivered">Default</span>' : ''}
                </div>
                <span class="stock">${esc(a.phone)}</span>
            </div>
            <p>${esc(a.addressLine1)}${a.addressLine2 ? `, ${esc(a.addressLine2)}` : ''}</p>
            <p>${esc(a.city)}, ${esc(a.state)} - ${esc(a.postalCode)}, ${esc(a.country)}</p>
            <div class="nav-actions">
                ${state.cart.length ? `<button type="button" class="btn btn-primary btn-sm" onclick="useAddressForCheckout(${Number(a.id)})">Deliver Here</button>` : ''}
                <button type="button" class="btn btn-secondary btn-sm" onclick="editSavedAddress(${Number(a.id)})">Edit</button>
                ${!a.isDefault ? `<button type="button" class="btn btn-secondary btn-sm" onclick="setDefaultAddress(${Number(a.id)})">Set Default</button>` : ''}
                <button type="button" class="btn btn-ghost btn-sm cart-remove-btn" onclick="deleteSavedAddress(${Number(a.id)})">Delete</button>
            </div>
        </article>
    `).join('');
}

document.getElementById('addressBookForm').onsubmit = async (e) => {
    e.preventDefault();
    const errBanner = document.getElementById('addressBookFormError');
    errBanner.classList.add('hidden');

    if (!state.token) {
        renderAddressesTab();
        openAuthModal('login');
        showToast('Please sign in or register before saving an address.', true);
        return;
    }

    const payload = readAndValidateAddressForm('addrBook', document.getElementById('addrBookIsDefault').checked);
    if (!payload) {
        errBanner.textContent = 'Please complete all highlighted shipping address fields.';
        errBanner.classList.remove('hidden');
        return;
    }

    try {
        if (state.editingAddressId != null) {
            await apiFetch(`/api/users/me/addresses/${state.editingAddressId}`, {
                method: 'PUT',
                body: JSON.stringify(payload)
            });
            showToast('Shipping address updated!');
        } else {
            const saved = await apiFetch('/api/users/me/addresses', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            state.selectedCheckoutAddressId = saved.id;
            showToast('Shipping address saved!');
        }
        state.editingAddressId = null;
        resetAddressForm('addrBook');
        await fetchMyAddresses();
        renderAddressesTab();
    } catch (err) {
        errBanner.textContent = err.message;
        errBanner.classList.remove('hidden');
    }
};

window.editSavedAddress = (id) => {
    const addr = state.addresses.find(a => a.id === id);
    if (!addr) return;
    state.editingAddressId = id;
    populateAddressBookForm(addr);
    renderAddressesTab();
};

window.setDefaultAddress = async (id) => {
    try {
        await apiFetch(`/api/users/me/addresses/${id}/default`, { method: 'PUT' });
        state.selectedCheckoutAddressId = id;
        await fetchMyAddresses();
        renderAddressesTab();
        showToast('Default shipping address updated');
    } catch (err) {
        showToast(err.message, true);
    }
};

window.deleteSavedAddress = async (id) => {
    try {
        await apiFetch(`/api/users/me/addresses/${id}`, { method: 'DELETE' });
        if (state.editingAddressId === id) {
            state.editingAddressId = null;
            resetAddressForm('addrBook');
        }
        await fetchMyAddresses();
        renderAddressesTab();
        showToast('Shipping address deleted');
    } catch (err) {
        showToast(err.message, true);
    }
};

window.useAddressForCheckout = async (id) => {
    state.selectedCheckoutAddressId = id;
    renderHeaderLocation();
    await openCartDrawer('address');
};

// Cart & Checkout Drawer
const cartModal = document.getElementById('cartModal');
document.getElementById('openCartBtn').onclick = () => openCartDrawer('cart');
document.getElementById('closeCartModalBtn').onclick = () => cartModal.classList.add('hidden');
cartModal.addEventListener('click', (e) => {
    if (e.target === cartModal) cartModal.classList.add('hidden');
});

document.getElementById('backToCartBtn').onclick = () => {
    openCartDrawer(state.cartStep === 'upi' ? 'address' : 'cart');
};
document.getElementById('cartSignInBtn').onclick = () => {
    state.pendingCheckout = true;
    cartModal.classList.add('hidden');
    openAuthModal('login');
};
document.getElementById('proceedToAddressBtn').onclick = async () => {
    if (!state.token) {
        state.pendingCheckout = true;
        cartModal.classList.add('hidden');
        openAuthModal('login');
        showToast('Please sign in or register to fill your shipping address.', true);
        return;
    }
    if (!state.cart.length) return;
    await fetchMyAddresses();
    await openCartDrawer('address');
};
document.getElementById('openAddressesPageFromCheckoutBtn').onclick = () => {
    cartModal.classList.add('hidden');
    switchTab('addresses');
};

async function openCartDrawer(step = 'cart') {
    if (!state.token || !state.cart.length) {
        state.cartStep = 'cart';
    } else if (step === 'upi' && state.upiIntent) {
        state.cartStep = 'upi';
    } else if (step === 'address' || step === 'upi') {
        state.cartStep = 'address';
    } else {
        state.cartStep = 'cart';
    }
    renderCartDrawer();
    cartModal.classList.remove('hidden');
}

function renderCartDrawer() {
    const canProceed = Boolean(state.token) && state.cart.length > 0;
    const isAddressStep = state.cartStep === 'address' && canProceed;
    const isUpiStep = state.cartStep === 'upi' && canProceed && Boolean(state.upiIntent);
    const isItemsStep = !isAddressStep && !isUpiStep;

    document.getElementById('backToCartBtn').classList.toggle('hidden', isItemsStep);
    document.getElementById('cartDrawerTitle').textContent = isUpiStep
        ? 'Pay via UPI'
        : isAddressStep
            ? 'Shipping & Payment'
            : 'Your Shopping Cart';

    document.getElementById('cartItems').classList.toggle('hidden', !isItemsStep);
    document.getElementById('cartFooterItems').classList.toggle('hidden', !isItemsStep);
    document.getElementById('cartStepAddress').classList.toggle('hidden', !isAddressStep);
    document.getElementById('cartFooterAddress').classList.toggle('hidden', !isAddressStep);
    document.getElementById('cartStepUpi').classList.toggle('hidden', !isUpiStep);
    document.getElementById('cartFooterUpi').classList.toggle('hidden', !isUpiStep);

    renderCartItemsList();
    if (isAddressStep) {
        renderCheckoutAddressStep();
        renderPaymentMethodSelection();
    } else if (isUpiStep) {
        renderUpiPaymentStep();
    }
}

function renderCartItemsList() {
    const container = document.getElementById('cartItems');
    const summaryEl = document.getElementById('cartItemSummary');
    const proceedBtn = document.getElementById('proceedToAddressBtn');
    const guestSignInBtn = document.getElementById('cartSignInBtn');
    const guestNotice = document.getElementById('cartGuestNotice');
    const isLoggedIn = Boolean(state.token && state.user);

    const totalCount = state.cart.reduce((sum, item) => sum + item.quantity, 0);
    if (summaryEl) {
        summaryEl.textContent = state.cartStep === 'upi'
            ? `Step 3 of 3 • ${totalCount} ${totalCount === 1 ? 'item' : 'items'}`
            : state.cartStep === 'address'
                ? `Step 2 of 3 • ${totalCount} ${totalCount === 1 ? 'item' : 'items'}`
                : `${totalCount} ${totalCount === 1 ? 'item' : 'items'}`;
    }

    if (!state.cart.length) {
        container.innerHTML = '<div class="cart-empty">Your cart is empty. Add products from the catalog to get started.</div>';
        document.getElementById('cartTotal').textContent = '₹0.00';
        document.getElementById('cartAddressTotal').textContent = '₹0.00';
        proceedBtn.disabled = true;
        proceedBtn.classList.toggle('hidden', !isLoggedIn);
        guestSignInBtn.classList.toggle('hidden', isLoggedIn || !state.cart.length);
        guestNotice.classList.add('hidden');
        return;
    }

    let total = 0;
    container.innerHTML = state.cart.map((item, idx) => {
        const product = state.products.find(p => p.id === item.productId) || {};
        const name = item.name || product.name || 'Product';
        const category = item.category || product.category || '';
        const description = item.description || product.description || '';
        const imageUrl = item.imageUrl || product.imageUrl || 'https://via.placeholder.com/160x160?text=ShopMesh';
        const unitPrice = Number(item.price ?? product.price ?? 0);
        const lineTotal = unitPrice * item.quantity;
        total += lineTotal;
        return `
            <article class="cart-item-card">
                <img class="cart-item-img" src="${esc(imageUrl)}" alt="${esc(name)}" />
                <div class="cart-item-info">
                    <div class="cart-item-title-row">
                        <h4 class="cart-item-title">${esc(name)}</h4>
                        ${category ? `<span class="chip">${esc(category)}</span>` : ''}
                    </div>
                    ${description ? `<p class="cart-item-desc">${esc(description)}</p>` : ''}
                    <div class="cart-item-bottom">
                        <div class="cart-item-pricing">
                            <span class="cart-unit-price">₹${unitPrice.toFixed(2)} each</span>
                            <strong class="cart-line-price">₹${lineTotal.toFixed(2)}</strong>
                        </div>
                        <div class="cart-item-actions">
                            <div class="cart-qty">
                                <button type="button" class="btn btn-ghost cart-qty-btn" aria-label="Decrease quantity" onclick="updateCartQty(${idx}, -1)">-</button>
                                <span>${Number(item.quantity)}</span>
                                <button type="button" class="btn btn-ghost cart-qty-btn" aria-label="Increase quantity" onclick="updateCartQty(${idx}, 1)">+</button>
                            </div>
                            <button type="button" class="btn btn-ghost btn-sm cart-remove-btn" onclick="removeCartItem(${idx})">Remove</button>
                        </div>
                    </div>
                </div>
            </article>
        `;
    }).join('');

    const formattedTotal = `₹${total.toFixed(2)}`;
    document.getElementById('cartTotal').textContent = formattedTotal;
    document.getElementById('cartAddressTotal').textContent = formattedTotal;

    proceedBtn.disabled = false;
    proceedBtn.classList.toggle('hidden', !isLoggedIn);
    guestSignInBtn.classList.toggle('hidden', isLoggedIn);
    guestNotice.classList.toggle('hidden', isLoggedIn);
}

function renderCheckoutAddressStep() {
    const savedSection = document.getElementById('checkoutSavedAddressesSection');
    const savedListEl = document.getElementById('checkoutSavedAddressesList');
    const newFormSection = document.getElementById('checkoutAddressForm');
    const useNewRadio = document.getElementById('checkoutUseNewRadio');
    const newOptionCard = document.getElementById('checkoutNewAddressOptionCard');
    const errBanner = document.getElementById('checkoutAddressError');
    errBanner.classList.add('hidden');

    const hasSaved = state.addresses.length > 0;
    savedSection.classList.toggle('hidden', !hasSaved);

    if (hasSaved) {
        if (state.selectedCheckoutAddressId !== 'new'
            && !state.addresses.some(a => a.id === state.selectedCheckoutAddressId)) {
            const def = state.addresses.find(a => a.isDefault) || state.addresses[0];
            state.selectedCheckoutAddressId = def.id;
        }
        const usingNew = state.selectedCheckoutAddressId === 'new';
        savedListEl.innerHTML = state.addresses.map(a => {
            const checked = a.id === state.selectedCheckoutAddressId;
            return `
                <label class="checkout-address-option ${checked ? 'selected' : ''}">
                    <input type="radio" name="checkoutAddressChoice" value="${Number(a.id)}" ${checked ? 'checked' : ''} onchange="selectCheckoutAddress(${Number(a.id)})" />
                    <div>
                        <div class="nav-actions">
                            <strong>${esc(a.fullName)}</strong>
                            <span class="chip">${esc(a.label || 'Home')}</span>
                            ${a.isDefault ? '<span class="badge badge-delivered">Default</span>' : ''}
                        </div>
                        <span>${esc(a.addressLine1)}${a.addressLine2 ? `, ${esc(a.addressLine2)}` : ''}</span>
                        <span class="stock">${esc(a.city)}, ${esc(a.state)} - ${esc(a.postalCode)}, ${esc(a.country)} • ${esc(a.phone)}</span>
                    </div>
                </label>
            `;
        }).join('');

        useNewRadio.checked = usingNew;
        newOptionCard.classList.toggle('selected', usingNew);
        useNewRadio.onchange = () => window.selectCheckoutAddress('new');
        newFormSection.classList.toggle('hidden', !usingNew);
    } else {
        state.selectedCheckoutAddressId = 'new';
        newFormSection.classList.remove('hidden');
    }
}

window.selectCheckoutAddress = (choice) => {
    state.selectedCheckoutAddressId = choice;
    renderHeaderLocation();
    renderCheckoutAddressStep();
};

window.updateCartQty = (idx, delta) => {
    const item = state.cart[idx];
    if (!item) return;
    const nextQty = item.quantity + delta;
    if (nextQty <= 0) {
        state.cart.splice(idx, 1);
    } else {
        item.quantity = nextQty;
    }
    renderCartBadge();
    renderCartDrawer();
};

window.removeCartItem = (idx) => {
    state.cart.splice(idx, 1);
    renderCartBadge();
    renderCartDrawer();
};

const UPI_ID_RE = /^[A-Za-z0-9._-]{2,64}@[A-Za-z0-9]{2,32}$/;

function getCartTotalAmount() {
    return Number(state.cart.reduce((sum, item) => {
        const product = state.products.find(p => p.id === item.productId) || {};
        const unitPrice = Number(item.price ?? product.price ?? 0);
        return sum + unitPrice * item.quantity;
    }, 0).toFixed(2));
}

function renderPaymentMethodSelection() {
    document.querySelectorAll('#paymentMethodSection [data-pm-card]').forEach(card => {
        const method = card.dataset.pmCard;
        const radio = card.querySelector('input[type="radio"]');
        const selected = method === state.paymentMethod;
        card.classList.toggle('selected', selected);
        if (radio) radio.checked = selected;
    });

    const isUpi = state.paymentMethod === 'UPI_COLLECT';
    document.getElementById('upiIdInputWrap').classList.toggle('hidden', !isUpi);

    const totalFormatted = `₹${getCartTotalAmount().toFixed(2)}`;
    document.getElementById('directFailureWrap').classList.toggle('hidden', isUpi);

    const placeBtn = document.getElementById('placeOrderBtn');
    placeBtn.textContent = isUpi
        ? `Continue to UPI Payment (${totalFormatted}) →`
        : `Place COD Order (${totalFormatted})`;
}

document.querySelectorAll('input[name="paymentMethod"]').forEach(radio => {
    radio.addEventListener('change', () => {
        state.paymentMethod = radio.value;
        const upiInput = document.getElementById('checkoutUpiId');
        const upiErr = document.getElementById('checkoutUpiIdError');
        setFieldError(upiInput, upiErr, '');
        renderPaymentMethodSelection();
    });
});

function renderUpiPaymentStep() {
    const intent = state.upiIntent;
    if (!intent) return;
    document.getElementById('upiTxnRefChip').textContent = intent.transactionRef;
    document.getElementById('upiPayAmount').textContent = `₹${Number(intent.amount).toFixed(2)}`;
    document.getElementById('upiMerchantVpaText').textContent = intent.merchantVpa;

    const custRow = document.getElementById('upiCustomerVpaRow');
    custRow.classList.toggle('hidden', !intent.customerUpiId);
    if (intent.customerUpiId) {
        document.getElementById('upiCustomerVpaText').textContent = intent.customerUpiId;
    }

    const qrContainer = document.getElementById('upiQrContainer');
    const parsed = new DOMParser().parseFromString(intent.qrSvg, 'image/svg+xml');
    const svgEl = parsed.documentElement;
    if (svgEl && svgEl.nodeName.toLowerCase() === 'svg' && !svgEl.querySelector('script')) {
        qrContainer.replaceChildren(document.importNode(svgEl, true));
    } else {
        qrContainer.textContent = 'QR unavailable';
    }

    document.getElementById('upiUniversalLink').href = intent.upiUri;
    document.getElementById('upiGpayLink').href = intent.gpayUri;
    document.getElementById('upiPhonepeLink').href = intent.phonepeUri;
}

async function copyTextWithToast(text, label) {
    try {
        await navigator.clipboard.writeText(text);
        showToast(`${label} copied`);
    } catch {
        showToast(text);
    }
}

document.getElementById('copyMerchantVpaBtn').onclick = () => {
    if (state.upiIntent?.merchantVpa) {
        copyTextWithToast(state.upiIntent.merchantVpa, 'Merchant UPI ID');
    }
};
document.getElementById('copyUpiUriBtn').onclick = () => {
    if (state.upiIntent?.upiUri) {
        copyTextWithToast(state.upiIntent.upiUri, 'UPI payment link');
    }
};

async function resolveSelectedOrEnteredShippingAddress() {
    const errBanner = document.getElementById('checkoutAddressError');
    errBanner.classList.add('hidden');

    const selectedSaved = state.addresses.find(a => a.id === state.selectedCheckoutAddressId);
    if (selectedSaved && state.selectedCheckoutAddressId !== 'new') {
        return selectedSaved.formattedAddress;
    }

    const shouldSave = document.getElementById('checkoutSaveAddressCheck').checked;
    const addressPayload = readAndValidateAddressForm('checkoutAddr', state.addresses.length === 0);
    if (!addressPayload) {
        errBanner.textContent = 'Please enter a complete shipping address first.';
        errBanner.classList.remove('hidden');
        return null;
    }
    if (shouldSave) {
        const saved = await apiFetch('/api/users/me/addresses', {
            method: 'POST',
            body: JSON.stringify(addressPayload)
        });
        await fetchMyAddresses();
        state.selectedCheckoutAddressId = saved.id;
        renderAddressesTab();
        return saved.formattedAddress;
    }
    return formatAddressString(addressPayload);
}

async function submitFinalOrder({ shippingAddress, paymentMethod, upiId = null, utrReference = null, paymentTransactionRef = null, simulatePaymentFailure = false }) {
    try {
        const order = await apiFetch('/api/orders', {
            method: 'POST',
            body: JSON.stringify({
                items: state.cart.map(c => ({ productId: c.productId, quantity: c.quantity })),
                shippingAddress,
                simulatePaymentFailure,
                paymentMethod,
                upiId,
                utrReference,
                paymentTransactionRef
            })
        });
        state.cart = [];
        state.cartStep = 'cart';
        state.upiIntent = null;
        state.checkoutShippingAddress = '';
        document.getElementById('upiUtrInput').value = '';
        document.getElementById('checkoutUpiId').value = '';
        document.getElementById('simulateFailureCheck').checked = false;
        document.getElementById('simulateUpiFailureCheck').checked = false;
        resetAddressForm('checkoutAddr');
        renderCartBadge();
        cartModal.classList.add('hidden');
        showToast(`Order #${order.id} placed! Status: ${order.status}`);
        switchTab('orders');
        loadProducts();
    } catch (err) {
        showToast(err.message, true);
        loadProducts();
    }
}

document.getElementById('placeOrderBtn').onclick = async () => {
    if (!state.token) {
        state.pendingCheckout = true;
        cartModal.classList.add('hidden');
        openAuthModal('login');
        showToast('Please sign in or register to place an order', true);
        return;
    }
    if (!state.cart.length) return;

    let finalShippingAddress;
    try {
        finalShippingAddress = await resolveSelectedOrEnteredShippingAddress();
    } catch (err) {
        const errBanner = document.getElementById('checkoutAddressError');
        errBanner.textContent = err.message;
        errBanner.classList.remove('hidden');
        return;
    }
    if (!finalShippingAddress) return;
    state.checkoutShippingAddress = finalShippingAddress;

    if (state.paymentMethod === 'UPI_QR' || state.paymentMethod === 'UPI_COLLECT') {
        const upiInput = document.getElementById('checkoutUpiId');
        const upiErrEl = document.getElementById('checkoutUpiIdError');
        const customerUpiId = upiInput.value.trim();
        setFieldError(upiInput, upiErrEl, '');

        if (state.paymentMethod === 'UPI_COLLECT' && !UPI_ID_RE.test(customerUpiId)) {
            setFieldError(upiInput, upiErrEl, 'Enter a valid UPI ID (e.g. yourname@okicici, name@ybl, mobile@paytm).');
            return;
        }
        try {
            const intent = await apiFetch('/api/payments/upi/intent', {
                method: 'POST',
                body: JSON.stringify({
                    amount: getCartTotalAmount(),
                    method: state.paymentMethod,
                    customerUpiId: state.paymentMethod === 'UPI_COLLECT' ? customerUpiId : null,
                    orderNote: `ShopMesh Order (${state.cart.length} items)`
                })
            });
            state.upiIntent = intent;
            document.getElementById('upiUtrInput').value = '';
            document.getElementById('simulateUpiFailureCheck').checked = false;
            await openCartDrawer('upi');
        } catch (err) {
            showToast(err.message, true);
        }
        return;
    }

    await submitFinalOrder({
        shippingAddress: finalShippingAddress,
        paymentMethod: state.paymentMethod,
        simulatePaymentFailure: document.getElementById('simulateFailureCheck').checked
    });
};

document.getElementById('confirmUpiOrderBtn').onclick = async () => {
    if (!state.token || !state.cart.length || !state.upiIntent) return;
    const utr = document.getElementById('upiUtrInput').value.trim();
    await submitFinalOrder({
        shippingAddress: state.checkoutShippingAddress,
        paymentMethod: state.upiIntent.method,
        upiId: state.upiIntent.customerUpiId,
        utrReference: utr || null,
        paymentTransactionRef: state.upiIntent.transactionRef,
        simulatePaymentFailure: document.getElementById('simulateUpiFailureCheck').checked
    });
};

// Orders & Delivery Tracking
document.getElementById('refreshOrdersBtn').onclick = loadOrders;

async function loadOrders() {
    if (!state.token) {
        els.ordersList.innerHTML = '<div class="card">Sign in to view your orders and delivery status.</div>';
        return;
    }
    try {
        const orders = await apiFetch('/api/orders');
        if (!orders.length) {
            els.ordersList.innerHTML = '<div class="card">No orders placed yet.</div>';
            return;
        }
        els.ordersList.innerHTML = orders.map(o => `
            <div class="order-card">
                <div class="order-top">
                    <div>
                        <strong>Order #${Number(o.id)}</strong>
                        <span class="badge ${o.status === 'FAILED' || o.status === 'CANCELLED' ? 'badge-failed' : o.status === 'DELIVERED' ? 'badge-delivered' : 'badge-status'}">${esc(o.status)}</span>
                        ${o.trackingNumber ? `<span class="chip">Tracking: ${esc(o.trackingNumber)}</span>` : ''}
                    </div>
                    <strong>₹${Number(o.total).toFixed(2)}</strong>
                </div>
                ${o.shippingAddress ? `<p class="stock">Ship to: ${esc(o.shippingAddress)}</p>` : ''}
                <ul class="order-items">
                    ${o.items.map(i => `<li>${esc(i.nameSnapshot)} × ${Number(i.quantity)} — ₹${Number(i.priceSnapshot).toFixed(2)}</li>`).join('')}
                </ul>
                <div class="nav-actions">
                    <button class="btn btn-secondary btn-sm" onclick="trackDelivery(${Number(o.id)})">Track Delivery</button>
                    <button class="btn btn-secondary btn-sm" onclick="viewPaymentReceipt(${Number(o.id)})">Payment Receipt</button>
                    ${['CREATED', 'PAID', 'CONFIRMED'].includes(o.status) ? `<button class="btn btn-danger btn-sm" onclick="cancelOrder(${Number(o.id)})">Cancel Order</button>` : ''}
                </div>
                <div id="payment-${Number(o.id)}"></div>
                <div id="tracking-${Number(o.id)}"></div>
            </div>
        `).join('');
    } catch (err) {
        els.ordersList.innerHTML = `<div class="card">${err.message}</div>`;
    }
}

window.viewPaymentReceipt = async (orderId) => {
    const slot = document.getElementById(`payment-${orderId}`);
    try {
        const p = await apiFetch(`/api/payments/order/${orderId}`);
        slot.innerHTML = `
            <div class="payment-receipt-box">
                <div class="order-top">
                    <strong>Payment: ${esc(p.paymentMethod)}</strong>
                    <span class="badge ${p.status === 'FAILED' ? 'badge-failed' : p.status === 'SUCCEEDED' ? 'badge-delivered' : 'badge-status'}">${esc(p.status)}</span>
                </div>
                <span>Amount: ₹${Number(p.amount).toFixed(2)} | Txn Ref: <code>${esc(p.transactionRef)}</code></span>
                ${p.upiId ? `<span>Customer UPI ID: ${esc(p.upiId)}</span>` : ''}
                ${p.utrReference ? `<span>UTR Reference: ${esc(p.utrReference)}</span>` : ''}
                ${p.failureReason ? `<span class="field-error">${esc(p.failureReason)}</span>` : ''}
            </div>
        `;
    } catch (err) {
        slot.innerHTML = `<p class="stock">No payment record (${esc(err.message)})</p>`;
    }
};

window.trackDelivery = async (orderId) => {
    const slot = document.getElementById(`tracking-${orderId}`);
    try {
        const d = await apiFetch(`/api/deliveries/order/${orderId}`);
        const steps = ['CONFIRMED', 'PACKED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED'];
        const currentIdx = steps.indexOf(d.status);
        slot.innerHTML = `
            <div class="stepper">
                ${steps.map((s, idx) => `<span class="step-pill ${idx <= currentIdx && currentIdx >= 0 ? 'done' : ''}">${esc(s)}</span>`).join('')}
            </div>
            <p class="stock">Carrier: ${esc(d.carrier)} | Est. Delivery: ${esc(d.estimatedDelivery)}</p>
            <ul class="order-items">
                ${(d.events || []).map(ev => `<li>[${esc(ev.status)}] ${esc(ev.location)} — ${esc(ev.notes)}</li>`).join('')}
            </ul>
        `;
    } catch (err) {
        slot.innerHTML = `<p class="stock">No active shipment (${err.message})</p>`;
    }
};

window.cancelOrder = async (orderId) => {
    try {
        await apiFetch(`/api/orders/${orderId}/cancel`, { method: 'POST' });
        showToast(`Order #${orderId} cancelled and stock restored`);
        loadOrders();
        loadProducts();
    } catch (err) {
        showToast(err.message, true);
    }
};

// Movable WhatsApp-Style AI Chatbot Widget
const chatLauncherBtn = document.getElementById('chatLauncherBtn');
const assistantDrawer = document.getElementById('assistantDrawer');

function clampValue(val, min, max) {
    return Math.min(Math.max(val, min), Math.max(min, max));
}

function positionAssistantNearLauncher() {
    if (assistantDrawer.classList.contains('hidden')) return;
    const launcherRect = chatLauncherBtn.getBoundingClientRect();
    const popupW = Math.min(370, window.innerWidth - 24);
    const popupH = Math.min(500, window.innerHeight - 24);
    const margin = 12;

    const alignRightLeft = launcherRect.right - popupW;
    const left = clampValue(
        alignRightLeft >= margin ? alignRightLeft : launcherRect.left,
        margin,
        window.innerWidth - popupW - margin
    );

    const spaceAbove = launcherRect.top - margin;
    const spaceBelow = window.innerHeight - launcherRect.bottom - margin;
    const top = spaceAbove >= popupH || spaceAbove >= spaceBelow
        ? clampValue(launcherRect.top - popupH - 10, margin, window.innerHeight - popupH - margin)
        : clampValue(launcherRect.bottom + 10, margin, window.innerHeight - popupH - margin);

    assistantDrawer.style.left = `${Math.round(left)}px`;
    assistantDrawer.style.top = `${Math.round(top)}px`;
    assistantDrawer.style.right = 'auto';
    assistantDrawer.style.bottom = 'auto';
}

function applyLauncherPosition(left, top) {
    const rect = chatLauncherBtn.getBoundingClientRect();
    const width = rect.width || 58;
    const height = rect.height || 58;
    const clampedLeft = clampValue(left, 10, window.innerWidth - width - 10);
    const clampedTop = clampValue(top, 10, window.innerHeight - height - 10);
    chatLauncherBtn.style.left = `${Math.round(clampedLeft)}px`;
    chatLauncherBtn.style.top = `${Math.round(clampedTop)}px`;
    chatLauncherBtn.style.right = 'auto';
    chatLauncherBtn.style.bottom = 'auto';
    positionAssistantNearLauncher();
    return { left: clampedLeft, top: clampedTop };
}

function restoreSavedLauncherPosition() {
    try {
        const raw = localStorage.getItem('shopmesh_bot_pos');
        if (!raw) return;
        const pos = JSON.parse(raw);
        if (typeof pos?.left === 'number' && typeof pos?.top === 'number') {
            applyLauncherPosition(pos.left, pos.top);
        }
    } catch {
        localStorage.removeItem('shopmesh_bot_pos');
    }
}

function toggleAssistantChat() {
    const willOpen = assistantDrawer.classList.contains('hidden');
    assistantDrawer.classList.toggle('hidden', !willOpen);
    if (willOpen) {
        positionAssistantNearLauncher();
        document.getElementById('assistantInput').focus();
    }
}

let dragState = null;

chatLauncherBtn.addEventListener('pointerdown', (e) => {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    const rect = chatLauncherBtn.getBoundingClientRect();
    dragState = {
        pointerId: e.pointerId,
        startX: e.clientX,
        startY: e.clientY,
        originLeft: rect.left,
        originTop: rect.top,
        moved: false
    };
    chatLauncherBtn.setPointerCapture(e.pointerId);
});

chatLauncherBtn.addEventListener('pointermove', (e) => {
    if (!dragState || e.pointerId !== dragState.pointerId) return;
    const dx = e.clientX - dragState.startX;
    const dy = e.clientY - dragState.startY;
    if (!dragState.moved && Math.hypot(dx, dy) > 6) {
        dragState.moved = true;
        chatLauncherBtn.classList.add('dragging');
    }
    if (dragState.moved) {
        applyLauncherPosition(dragState.originLeft + dx, dragState.originTop + dy);
    }
});

function finishLauncherPointer(e) {
    if (!dragState || e.pointerId !== dragState.pointerId) return;
    if (chatLauncherBtn.hasPointerCapture(e.pointerId)) {
        chatLauncherBtn.releasePointerCapture(e.pointerId);
    }
    chatLauncherBtn.classList.remove('dragging');
    const wasMoved = dragState.moved;
    dragState = null;

    if (wasMoved) {
        const rect = chatLauncherBtn.getBoundingClientRect();
        localStorage.setItem('shopmesh_bot_pos', JSON.stringify({ left: rect.left, top: rect.top }));
    } else {
        toggleAssistantChat();
    }
}

chatLauncherBtn.addEventListener('pointerup', finishLauncherPointer);
chatLauncherBtn.addEventListener('pointercancel', finishLauncherPointer);
chatLauncherBtn.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        toggleAssistantChat();
    }
});

window.addEventListener('resize', () => {
    if (chatLauncherBtn.style.left && chatLauncherBtn.style.top) {
        applyLauncherPosition(parseFloat(chatLauncherBtn.style.left), parseFloat(chatLauncherBtn.style.top));
    } else {
        positionAssistantNearLauncher();
    }
});

document.getElementById('closeAssistantBtn').onclick = () => assistantDrawer.classList.add('hidden');
restoreSavedLauncherPosition();

document.getElementById('assistantForm').onsubmit = async (e) => {
    e.preventDefault();
    if (!state.token) {
        openAuthModal('login');
        showToast('Please sign in to use the Shopping Assistant', true);
        return;
    }
    const input = document.getElementById('assistantInput');
    const question = input.value.trim();
    if (!question) return;
    const log = document.getElementById('assistantMessages');
    log.innerHTML += `<div class="msg msg-user">${esc(question)}</div>`;
    input.value = '';
    try {
        const res = await apiFetch('/api/ai/assistant', {
            method: 'POST',
            body: JSON.stringify({ question })
        });
        const items = Array.isArray(res.products) ? res.products : [];
        cacheProducts(items);
        const cardsHtml = items.length ? `
            <div class="bot-product-list">
                ${items.map(p => `
                    <div class="bot-product-card">
                        <img class="bot-product-img" src="${esc(p.imageUrl || 'logo.png')}" alt="${esc(p.name)}" />
                        <div class="bot-product-info">
                            <span class="bot-product-name">${esc(p.name)}</span>
                            <span class="bot-product-meta">₹${Number(p.price).toFixed(2)} <span class="bot-product-stock">&bull; ${p.stock > 0 ? `${p.stock} left` : 'Out of stock'}</span></span>
                        </div>
                        <button type="button" class="btn btn-primary btn-sm" ${p.stock <= 0 ? 'disabled' : ''} onclick="addToCart(${Number(p.id)})">Add</button>
                    </div>
                `).join('')}
            </div>
        ` : '';
        const sources = (res.sources || []).length ? `<br><small class="stock">Sources: ${esc(res.sources.join(', '))}</small>` : '';
        log.innerHTML += `<div class="msg msg-bot"><div class="bot-answer-text">${esc(res.answer)}</div>${cardsHtml}${sources}</div>`;
        log.scrollTop = log.scrollHeight;
    } catch (err) {
        log.innerHTML += `<div class="msg msg-bot">${esc(err.message)}</div>`;
    }
};

// Admin Panel
document.getElementById('generateCopyBtn').onclick = async () => {
    const name = document.getElementById('prodName').value.trim();
    const category = document.getElementById('prodCategory').value;
    const features = document.getElementById('prodFeatures').value.trim();
    if (!name || !features) {
        showToast('Enter product name and features first', true);
        return;
    }
    try {
        const res = await apiFetch('/api/ai/product-description', {
            method: 'POST',
            body: JSON.stringify({ name, category, features })
        });
        document.getElementById('prodDescription').value = res.description;
        const preview = document.getElementById('aiTagsPreview');
        preview.innerHTML = (res.tags || []).map(t => `<span class="chip">#${t}</span>`).join('');
        preview.classList.remove('hidden');
        showToast(`Generated AI copy (${res.cached ? 'cached' : res.provider})`);
    } catch (err) {
        showToast(err.message, true);
    }
};

document.getElementById('createProductForm').onsubmit = async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/products', {
            method: 'POST',
            body: JSON.stringify({
                name: document.getElementById('prodName').value.trim(),
                category: document.getElementById('prodCategory').value,
                description: document.getElementById('prodDescription').value.trim(),
                price: Number(document.getElementById('prodPrice').value),
                stock: Number(document.getElementById('prodStock').value),
                imageUrl: document.getElementById('prodImageUrl').value.trim() || null
            })
        });
        showToast('Product saved!');
        e.target.reset();
        loadProducts();
        apiFetch('/api/ai/admin/reindex', { method: 'POST' }).catch(() => {});
    } catch (err) {
        showToast(err.message, true);
    }
};

document.getElementById('reindexBtn').onclick = async () => {
    try {
        const res = await apiFetch('/api/ai/admin/reindex', { method: 'POST' });
        showToast(`Reindexed ${res.indexedProducts} products into RAG store`);
    } catch (err) {
        showToast(err.message, true);
    }
};

document.getElementById('refreshDeliveriesBtn').onclick = loadAdminDeliveries;

async function loadAdminDeliveries() {
    if (!state.token || state.user?.role !== 'ADMIN') return;
    try {
        const list = await apiFetch('/api/deliveries');
        const nextMap = {
            CONFIRMED: 'PACKED',
            PACKED: 'SHIPPED',
            SHIPPED: 'OUT_FOR_DELIVERY',
            OUT_FOR_DELIVERY: 'DELIVERED'
        };
        els.adminDeliveriesList.innerHTML = list.map(d => {
            const next = nextMap[d.status];
            return `
                <div class="order-card">
                    <div class="order-top">
                        <strong>Order #${d.orderId} (${d.trackingNumber})</strong>
                        <span class="badge badge-status">${d.status}</span>
                    </div>
                    <p class="stock">${d.shippingAddress}</p>
                    ${next ? `<button class="btn btn-primary btn-sm" onclick="advanceDelivery(${d.id}, '${next}')">Mark ${next}</button>` : ''}
                </div>
            `;
        }).join('') || '<p class="stock">No shipments yet.</p>';
    } catch (err) {
        els.adminDeliveriesList.innerHTML = `<p class="stock">${err.message}</p>`;
    }
}

window.advanceDelivery = async (deliveryId, status) => {
    try {
        await apiFetch(`/api/deliveries/${deliveryId}/status`, {
            method: 'PATCH',
            body: JSON.stringify({ status })
        });
        showToast(`Delivery #${deliveryId} updated to ${status}`);
        loadAdminDeliveries();
    } catch (err) {
        showToast(err.message, true);
    }
};

renderAuthArea();
renderAddressesTab();
renderCartBadge();
validateStoredSession().finally(() => loadProducts());
