function resolveApiBase() {
    const param = new URLSearchParams(window.location.search).get('api');
    if (param) return param.trim().replace(/\/+$/, '');
    const { hostname, port, origin } = window.location;
    if (hostname && hostname !== 'localhost' && hostname !== '127.0.0.1' && !hostname.endsWith('github.io') && (!port || port === '80' || port === '443')) {
        return origin;
    }
    return 'http://localhost:8080';
}

const state = {
    apiBase: resolveApiBase(),
    token: localStorage.getItem('shopmesh_token') || '',
    user: JSON.parse(localStorage.getItem('shopmesh_user') || 'null'),
    cart: JSON.parse(localStorage.getItem('shopmesh_cart') || '[]'),
    authMode: 'login',
    products: []
};

const els = {
    authArea: document.getElementById('authArea'),
    adminTabBtn: document.getElementById('adminTabBtn'),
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

function renderAuthArea() {
    if (state.user && state.token) {
        els.authArea.innerHTML = `
            <span class="chip">${esc(state.user.name)} (${esc(state.user.role)})</span>
            <button class="btn btn-secondary btn-sm" id="logoutBtn">Logout</button>
        `;
        document.getElementById('logoutBtn').onclick = () => {
            clearSession();
            switchTab('catalog');
            showToast('Logged out');
        };
        els.adminTabBtn.classList.toggle('hidden', state.user.role !== 'ADMIN');
    } else {
        els.authArea.innerHTML = `<button class="btn btn-secondary btn-sm" id="openAuthBtn">Sign In</button>`;
        document.getElementById('openAuthBtn').onclick = () => openAuthModal('login');
        els.adminTabBtn.classList.add('hidden');
    }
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
    if (tabName === 'orders') loadOrders();
    if (tabName === 'admin') loadAdminDeliveries();
}

document.querySelectorAll('.tab-btn').forEach(btn => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
});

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
    const product = state.products.find(p => p.id === productId);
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
    localStorage.removeItem('shopmesh_token');
    localStorage.removeItem('shopmesh_user');
    renderAuthArea();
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
    } catch {
        clearSession();
    }
}

// Cart drawer
const cartModal = document.getElementById('cartModal');
document.getElementById('openCartBtn').onclick = () => {
    renderCartModal();
    cartModal.classList.remove('hidden');
};
document.getElementById('closeCartModalBtn').onclick = () => cartModal.classList.add('hidden');
cartModal.addEventListener('click', (e) => {
    if (e.target === cartModal) cartModal.classList.add('hidden');
});

function renderCartModal() {
    const container = document.getElementById('cartItems');
    const summaryEl = document.getElementById('cartItemSummary');
    const placeOrderBtn = document.getElementById('placeOrderBtn');
    const totalCount = state.cart.reduce((sum, item) => sum + item.quantity, 0);
    if (summaryEl) {
        summaryEl.textContent = `${totalCount} ${totalCount === 1 ? 'item' : 'items'}`;
    }
    if (!state.cart.length) {
        container.innerHTML = '<div class="cart-empty">Your cart is empty. Add products from the catalog to get started.</div>';
        document.getElementById('cartTotal').textContent = '₹0.00';
        placeOrderBtn.disabled = true;
        return;
    }
    placeOrderBtn.disabled = false;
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
    document.getElementById('cartTotal').textContent = `₹${total.toFixed(2)}`;
}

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
    renderCartModal();
};

window.removeCartItem = (idx) => {
    state.cart.splice(idx, 1);
    renderCartBadge();
    renderCartModal();
};

document.getElementById('placeOrderBtn').onclick = async () => {
    if (!state.token) {
        cartModal.classList.add('hidden');
        openAuthModal('login');
        showToast('Please sign in to place an order', true);
        return;
    }
    if (!state.cart.length) return;
    try {
        const order = await apiFetch('/api/orders', {
            method: 'POST',
            body: JSON.stringify({
                items: state.cart.map(c => ({ productId: c.productId, quantity: c.quantity })),
                shippingAddress: document.getElementById('checkoutAddress').value.trim(),
                simulatePaymentFailure: document.getElementById('simulateFailureCheck').checked
            })
        });
        state.cart = [];
        renderCartBadge();
        cartModal.classList.add('hidden');
        showToast(`Order #${order.id} placed! Status: ${order.status}`);
        switchTab('orders');
        loadProducts();
    } catch (err) {
        showToast(err.message, true);
        loadProducts();
    }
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
                <ul class="order-items">
                    ${o.items.map(i => `<li>${esc(i.nameSnapshot)} × ${Number(i.quantity)} — ₹${Number(i.priceSnapshot).toFixed(2)}</li>`).join('')}
                </ul>
                <div class="nav-actions">
                    <button class="btn btn-secondary btn-sm" onclick="trackDelivery(${Number(o.id)})">Track Delivery</button>
                    ${['CREATED', 'PAID', 'CONFIRMED'].includes(o.status) ? `<button class="btn btn-danger btn-sm" onclick="cancelOrder(${Number(o.id)})">Cancel Order</button>` : ''}
                </div>
                <div id="tracking-${Number(o.id)}"></div>
            </div>
        `).join('');
    } catch (err) {
        els.ordersList.innerHTML = `<div class="card">${err.message}</div>`;
    }
}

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

// AI Assistant Drawer
const assistantDrawer = document.getElementById('assistantDrawer');
document.getElementById('openAssistantBtn').onclick = () => assistantDrawer.classList.remove('hidden');
document.getElementById('closeAssistantBtn').onclick = () => assistantDrawer.classList.add('hidden');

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
        const sources = (res.sources || []).length ? `<br><small>Sources: ${esc(res.sources.join(', '))}</small>` : '';
        log.innerHTML += `<div class="msg msg-bot">${esc(res.answer)}${sources}</div>`;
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
renderCartBadge();
validateStoredSession().finally(() => loadProducts());
