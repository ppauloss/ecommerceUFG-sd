// TechStore E-Commerce — Frontend integrado exclusivamente ao API Gateway (:8080)
const gatewayInput = document.getElementById("gatewayUrl");
const jwtTokenInput = document.getElementById("jwtTokenInput");
const loginView = document.getElementById("loginView");
const appContent = document.getElementById("appContent");
const mainNav = document.getElementById("mainNav");
const btnOpenCart = document.getElementById("btnOpenCart");
const userLoggedIn = document.getElementById("userLoggedIn");
const userNameDisplay = document.getElementById("userNameDisplay");

const productsGrid = document.getElementById("productsGrid");
const searchInput = document.getElementById("searchInput");
const purchasesList = document.getElementById("purchasesList");
const comprasBadge = document.getElementById("comprasBadge");
const totalItensComprados = document.getElementById("totalItensComprados");
const valorTotalGasto = document.getElementById("valorTotalGasto");

const cartDrawer = document.getElementById("cartDrawer");
const cartOverlay = document.getElementById("cartOverlay");
const cartItemsContainer = document.getElementById("cartItemsContainer");
const cartCountBadge = document.getElementById("cartCountBadge");
const cartHeaderSub = document.getElementById("cartHeaderSub");
const cartTotalItems = document.getElementById("cartTotalItems");
const cartTotalPrice = document.getElementById("cartTotalPrice");

const devModal = document.getElementById("devModal");
const httpInspector = document.getElementById("httpInspector");
const toastContainer = document.getElementById("toastContainer");
const btnThemeToggle = document.getElementById("btnThemeToggle");
const themeIcon = document.getElementById("themeIcon");

// Estado local da loja
let catalogoProdutos = [];
let historicoPedidos = [];
let carrinho = []; // [{ id, item, preco, quantidade, disponivel }]
let filtroComprasAtual = "ACEITO";

// Configura URL padrão do API Gateway (carrega de /config.json no Cloud Run ou usa localhost:8080 localmente)
gatewayInput.value = `http://${window.location.hostname || "localhost"}:8080`;

async function carregarConfiguracaoAmbiente() {
    try {
        const resp = await fetch("/config.json");
        if (resp.ok) {
            const cfg = await resp.json();
            if (cfg && cfg.gatewayUrl) {
                gatewayInput.value = cfg.gatewayUrl;
            }
        }
    } catch (_) {
        // Mantém fallback local quando aberto sem /config.json
    }
}
carregarConfiguracaoAmbiente();

// 1. Dark / Light Mode Toggle (canto superior direito)
function aplicarTema(tema) {
    document.documentElement.setAttribute("data-theme", tema);
    themeIcon.textContent = tema === "dark" ? "☀️" : "🌙";
    localStorage.setItem("techstore_theme", tema);
}

const temaSalvo = localStorage.getItem("techstore_theme") || "dark";
aplicarTema(temaSalvo);

btnThemeToggle.addEventListener("click", () => {
    const atual = document.documentElement.getAttribute("data-theme");
    aplicarTema(atual === "dark" ? "light" : "dark");
});

// Formatador de moeda Real (R$)
function formatarMoeda(valor) {
    return Number(valor || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

// Ícones e categorias visuais por tipo de produto
function obterMetaVisual(nome) {
    const chave = (nome || "").toLowerCase();
    if (chave.includes("notebook") || chave.includes("laptop")) return { icone: "💻", categoria: "Notebooks & Portáteis" };
    if (chave.includes("teclado")) return { icone: "⌨️", categoria: "Periféricos Mecânicos" };
    if (chave.includes("mouse")) return { icone: "🖱️", categoria: "Periféricos de Precisão" };
    if (chave.includes("monitor") || chave.includes("tela")) return { icone: "🖥️", categoria: "Monitores UltraWide" };
    if (chave.includes("headset") || chave.includes("fone")) return { icone: "🎧", categoria: "Áudio & Imersão" };
    if (chave.includes("cadeira")) return { icone: "🪑", categoria: "Ergonomia & Gamer" };
    if (chave.includes("webcam") || chave.includes("camera")) return { icone: "📷", categoria: "Streaming & Vídeo" };
    return { icone: "⚡", categoria: "Hardware & Tecnologia" };
}

function mostrarToast(texto, tipo = "success") {
    const el = document.createElement("div");
    el.className = `toast ${tipo}`;
    el.textContent = texto;
    toastContainer.appendChild(el);
    setTimeout(() => el.remove(), 4000);
}

// Registro no Inspetor Técnico (Modal do Professor)
function registrarLogHttp(metodo, caminho, status, enviado, recebido) {
    const placeholder = httpInspector.querySelector(".inspector-placeholder");
    if (placeholder) placeholder.remove();

    const horario = new Date().toLocaleTimeString();
    const div = document.createElement("div");
    div.className = "inspector-entry";
    div.innerHTML = `
        <div class="inspector-meta">
            <span>[${horario}]</span>
            <strong>${metodo} ${caminho}</strong>
            <span>➔ HTTP ${status}</span>
        </div>
        <div class="inspector-pre">${enviado ? "Payload: " + JSON.stringify(enviado) + "\n" : ""}Resposta: ${typeof recebido === "string" ? recebido : JSON.stringify(recebido)}</div>
    `;
    httpInspector.prepend(div);
}

async function chamarGateway(metodo, caminho, bodyObj = null, tokenOverride = undefined) {
    const baseUrl = gatewayInput.value.replace(/\/+$/, "");
    const headers = { "Accept": "application/json" };
    if (bodyObj !== null) headers["Content-Type"] = "application/json";

    const token = tokenOverride !== undefined ? tokenOverride : jwtTokenInput.value.trim();
    if (token) headers["Authorization"] = `Bearer ${token}`;

    try {
        const resp = await fetch(`${baseUrl}${caminho}`, {
            method: metodo,
            headers,
            body: bodyObj !== null ? JSON.stringify(bodyObj) : null
        });

        const texto = await resp.text();
        let dados = texto;
        try {
            dados = texto ? JSON.parse(texto) : "(Corpo vazio — bloqueado na borda pelo filtro JWT com 401)";
        } catch (_) {}

        registrarLogHttp(metodo, caminho, resp.status, bodyObj, dados);
        return { ok: resp.ok, status: resp.status, data: dados };
    } catch (e) {
        registrarLogHttp(metodo, caminho, "ERRO DE REDE", bodyObj, e.message);
        mostrarToast("Erro ao conectar ao API Gateway (:8080).", "error");
        return { ok: false, status: 0, data: null };
    }
}

// Navegação entre Telas (Vitrine, Minhas Compras, Estoque)
function navegarPara(viewName) {
    document.querySelectorAll(".nav-link").forEach(btn => {
        btn.classList.toggle("active", btn.dataset.view === viewName);
    });
    document.querySelectorAll(".store-view").forEach(sec => {
        sec.style.display = sec.id === `view-${viewName}` ? "block" : "none";
    });
}

document.querySelectorAll(".nav-link").forEach(btn => {
    btn.addEventListener("click", () => navegarPara(btn.dataset.view));
});

document.getElementById("brandLogoBtn").addEventListener("click", () => {
    if (jwtTokenInput.value.trim()) navegarPara("vitrine");
});

// Controle de Sessão (Login / Logout)
function atualizarSessaoUI(usuario = "aluno") {
    const logado = jwtTokenInput.value.trim().length > 0;
    loginView.style.display = logado ? "none" : "flex";
    appContent.style.display = logado ? "block" : "none";
    mainNav.style.display = logado ? "flex" : "none";
    btnOpenCart.style.display = logado ? "flex" : "none";
    userLoggedIn.style.display = logado ? "flex" : "none";
    if (logado) userNameDisplay.textContent = usuario;
}

document.getElementById("loginForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const usuario = document.getElementById("usuario").value.trim();
    const senha = document.getElementById("senha").value;

    const res = await chamarGateway("POST", "/auth/login", { usuario, senha }, "");
    if (res.ok && res.data && res.data.token) {
        jwtTokenInput.value = res.data.token;
        atualizarSessaoUI(res.data.usuario || usuario);
        mostrarToast(`Bem-vindo, ${usuario}! Boas compras.`);
        await carregarCatalogo();
        await carregarCompras();
    } else {
        mostrarToast("Usuário ou senha incorretos (HTTP 401).", "error");
    }
});

document.getElementById("btnLogout").addEventListener("click", () => {
    jwtTokenInput.value = "";
    carrinho = [];
    renderizarCarrinho();
    fecharCarrinho();
    atualizarSessaoUI();
    mostrarToast("Sessão encerrada com sucesso.");
});

// 2. Vitrine de Produtos
async function carregarCatalogo() {
    const res = await chamarGateway("GET", "/produtos");
    if (!res.ok || !Array.isArray(res.data)) {
        if (res.status === 503 || res.status === 504) {
            const msg = (res.data && res.data.mensagem) || "O microsserviço de estoque está temporariamente indisponível.";
            productsGrid.innerHTML = `
                <div class="resilience-banner">
                    <div>
                        <h3 style="margin-bottom: 0.35rem;">⚠️ Catálogo em Modo de Resiliência (HTTP ${res.status})</h3>
                        <p style="color: var(--text-muted); font-size: 0.9rem;">${msg}</p>
                        <p style="color: var(--text-muted); font-size: 0.85rem; margin-top: 0.35rem;">
                            O <strong>pedido-service</strong> continua operando de forma independente! Você ainda pode consultar <em>Minhas Compras</em> ou enviar um pedido em modo de contingência (Fallback).
                        </p>
                    </div>
                    <div style="display: flex; gap: 0.6rem; flex-wrap: wrap;">
                        <button type="button" class="btn btn-warning" onclick="pedidoContingencia('notebook', 1)">⚡ Pedido em Contingência (1x Notebook)</button>
                        <button type="button" class="btn btn-secondary" onclick="carregarCatalogo()">🔄 Tentar Novamente</button>
                    </div>
                </div>
            `;
            mostrarToast(`⚠️ Estoque indisponível (HTTP ${res.status} após retries).`, "error");
        }
        return;
    }
    catalogoProdutos = res.data;
    renderizarVitrine();
}

window.pedidoContingencia = async function(item, quantidade) {
    const res = await chamarGateway("POST", "/pedidos", { item, quantidade });
    if (res.ok && res.data) {
        mostrarToast(`⏳ ${res.data.status}: ${res.data.mensagem}`);
        await carregarCompras();
        filtroComprasAtual = "TODOS";
        document.querySelectorAll(".filter-btn").forEach(b => b.classList.toggle("active", b.dataset.filter === "TODOS"));
        renderizarCompras();
        navegarPara("compras");
    } else if (res.status === 503 || res.status === 504) {
        mostrarToast((res.data && res.data.mensagem) || `Serviço de pedidos indisponível (HTTP ${res.status}).`, "error");
    }
};

function renderizarVitrine() {
    const termo = (searchInput.value || "").toLowerCase().trim();
    const filtrados = catalogoProdutos.filter(p => p.item.toLowerCase().includes(termo));

    if (filtrados.length === 0) {
        productsGrid.innerHTML = `<p>Nenhum produto encontrado para "${termo}".</p>`;
        return;
    }

    productsGrid.innerHTML = filtrados.map(p => {
        const meta = obterMetaVisual(p.item);
        const disponivel = p.quantidade > 0;
        const preco = Number(p.preco || 299.90);
        const parcela = formatarMoeda(preco / 10);

        return `
            <article class="product-card">
                <div class="product-visual">
                    <span>${meta.icone}</span>
                    <span class="stock-pill ${disponivel ? 'in-stock' : 'out-stock'}">
                        ${disponivel ? `${p.quantidade} disponíveis` : 'Esgotado'}
                    </span>
                </div>
                <div class="product-body">
                    <span class="product-cat">${meta.categoria}</span>
                    <h3 class="product-name">${p.item}</h3>
                    <div class="product-price-box">
                        <div class="product-price">${formatarMoeda(preco)}</div>
                        <div class="product-installment">em até 10x de ${parcela} sem juros</div>
                    </div>

                    <div class="product-actions">
                        <div class="qty-row">
                            <span style="font-size: 0.8rem; color: var(--text-muted); font-weight: 600;">Quantidade:</span>
                            <div class="qty-control">
                                <button type="button" class="qty-btn" onclick="ajustarInputCard('${p.id}', -1)">−</button>
                                <input type="number" id="qty-card-${p.id}" class="qty-input" value="1" min="1">
                                <button type="button" class="qty-btn" onclick="ajustarInputCard('${p.id}', 1)">+</button>
                            </div>
                        </div>

                        <div class="action-buttons-row">
                            <button type="button" class="btn btn-soft" onclick="adicionarDoCardAoCarrinho('${p.id}', false)">
                                🛒 + Carrinho
                            </button>
                            <button type="button" class="btn btn-primary" onclick="adicionarDoCardAoCarrinho('${p.id}', true)">
                                ⚡ Comprar
                            </button>
                        </div>
                    </div>
                </div>
            </article>
        `;
    }).join("");
}

searchInput.addEventListener("input", renderizarVitrine);
document.getElementById("btnRefreshCatalog").addEventListener("click", carregarCatalogo);

window.ajustarInputCard = function(id, delta) {
    const input = document.getElementById(`qty-card-${id}`);
    if (!input) return;
    const atual = parseInt(input.value, 10) || 1;
    input.value = Math.max(1, atual + delta);
};

// 3. Carrinho de Compras (Adicionar, Alterar Quantidade, Remover, Finalizar Compra)
function abrirCarrinho() {
    cartOverlay.style.display = "block";
    cartDrawer.classList.add("open");
}

function fecharCarrinho() {
    cartDrawer.classList.remove("open");
    setTimeout(() => { cartOverlay.style.display = "none"; }, 250);
}

btnOpenCart.addEventListener("click", abrirCarrinho);
document.getElementById("btnCloseCart").addEventListener("click", fecharCarrinho);
cartOverlay.addEventListener("click", fecharCarrinho);

window.adicionarDoCardAoCarrinho = function(id, abrirImediatamente) {
    const produto = catalogoProdutos.find(p => p.id === id);
    if (!produto) return;

    const input = document.getElementById(`qty-card-${id}`);
    const qtdAdicionar = input ? Math.max(1, parseInt(input.value, 10) || 1) : 1;

    const itemExistente = carrinho.find(c => c.item.toLowerCase() === produto.item.toLowerCase());
    if (itemExistente) {
        itemExistente.quantidade += qtdAdicionar;
    } else {
        carrinho.push({
            id: produto.id,
            item: produto.item,
            preco: Number(produto.preco || 299.90),
            quantidade: qtdAdicionar
        });
    }

    if (input) input.value = 1;
    renderizarCarrinho();

    if (abrirImediatamente) {
        abrirCarrinho();
    } else {
        mostrarToast(`🛒 ${qtdAdicionar}x "${produto.item}" adicionado ao carrinho!`);
    }
};

window.alterarQtdCarrinho = function(itemNome, delta) {
    const idx = carrinho.findIndex(c => c.item === itemNome);
    if (idx === -1) return;

    carrinho[idx].quantidade += delta;
    if (carrinho[idx].quantidade <= 0) {
        carrinho.splice(idx, 1);
    }
    renderizarCarrinho();
};

window.removerDoCarrinho = function(itemNome) {
    carrinho = carrinho.filter(c => c.item !== itemNome);
    renderizarCarrinho();
    mostrarToast(`Item "${itemNome}" removido do carrinho.`);
};

document.getElementById("btnClearCart").addEventListener("click", () => {
    carrinho = [];
    renderizarCarrinho();
});

function renderizarCarrinho() {
    const totalUnidades = carrinho.reduce((acc, c) => acc + c.quantidade, 0);
    const valorSoma = carrinho.reduce((acc, c) => acc + (c.preco * c.quantidade), 0);

    cartCountBadge.textContent = totalUnidades;
    cartHeaderSub.textContent = `${carrinho.length} produto(s) no carrinho`;
    cartTotalItems.textContent = `${totalUnidades} un.`;
    cartTotalPrice.textContent = formatarMoeda(valorSoma);

    if (carrinho.length === 0) {
        cartItemsContainer.innerHTML = `
            <div style="text-align: center; padding: 3rem 1rem; color: var(--text-muted);">
                <div style="font-size: 3rem; margin-bottom: 0.5rem;">🛍️</div>
                <p>Seu carrinho está vazio.</p>
                <p style="font-size: 0.8rem; margin-top: 0.3rem;">Adicione produtos da vitrine para comprar.</p>
            </div>
        `;
        return;
    }

    cartItemsContainer.innerHTML = carrinho.map(c => {
        const meta = obterMetaVisual(c.item);
        const subtotalItem = c.preco * c.quantidade;
        return `
            <div class="cart-item">
                <div class="cart-item-info">
                    <span class="cart-item-icon">${meta.icone}</span>
                    <div>
                        <div class="cart-item-title">${c.item}</div>
                        <div class="cart-item-sub">${formatarMoeda(c.preco)} un. ➔ <strong>${formatarMoeda(subtotalItem)}</strong></div>
                    </div>
                </div>
                <div class="cart-item-controls">
                    <div class="qty-control">
                        <button type="button" class="qty-btn" onclick="alterarQtdCarrinho('${c.item}', -1)">−</button>
                        <span style="padding: 0 0.5rem; font-weight: 700; font-size: 0.86rem;">${c.quantidade}</span>
                        <button type="button" class="qty-btn" onclick="alterarQtdCarrinho('${c.item}', 1)">+</button>
                    </div>
                    <button type="button" class="btn-remove-item" onclick="removerDoCarrinho('${c.item}')" title="Remover produto">🗑️</button>
                </div>
            </div>
        `;
    }).join("");
}

// Finalizar Compra (Checkout de todos os itens do carrinho via API Gateway + gRPC)
document.getElementById("btnCheckout").addEventListener("click", async () => {
    if (carrinho.length === 0) {
        mostrarToast("Adicione pelo menos um produto ao carrinho antes de finalizar!", "error");
        return;
    }

    let aprovados = 0;
    let pendentes = 0;
    let rejeitados = 0;

    for (const itemCarrinho of [...carrinho]) {
        const res = await chamarGateway("POST", "/pedidos", {
            item: itemCarrinho.item,
            quantidade: itemCarrinho.quantidade
        });

        if (res.ok && res.data) {
            if (res.data.status === "ACEITO") {
                aprovados++;
            } else if (res.data.status === "PENDENTE_ESTOQUE") {
                pendentes++;
                mostrarToast(`⏳ ${itemCarrinho.item}: ${res.data.mensagem}`);
            } else {
                rejeitados++;
                mostrarToast(`⚠️ ${itemCarrinho.item}: ${res.data.mensagem}`, "error");
            }
        } else if (res.status === 503 || res.status === 504) {
            mostrarToast((res.data && res.data.mensagem) || `Serviço temporariamente indisponível (HTTP ${res.status}).`, "error");
        }
    }

    carrinho = [];
    renderizarCarrinho();
    fecharCarrinho();

    await carregarCatalogo();
    await carregarCompras();

    if (aprovados > 0) {
        mostrarToast(`🎉 Compra concluída! ${aprovados} pedido(s) confirmado(s). Confira em "Minhas Compras".`);
        navegarPara("compras");
    } else if (pendentes > 0) {
        filtroComprasAtual = "PENDENTE_ESTOQUE";
        document.querySelectorAll(".filter-btn").forEach(b => b.classList.toggle("active", b.dataset.filter === "PENDENTE_ESTOQUE"));
        renderizarCompras();
        navegarPara("compras");
    }
});

// 4. Tela Separada: Minhas Compras (com Quantidade e Valor Pago)
async function carregarCompras() {
    const res = await chamarGateway("GET", "/pedidos");
    if (!res.ok || !Array.isArray(res.data)) return;

    historicoPedidos = res.data;
    renderizarCompras();
}

function renderizarCompras() {
    const comprasAprovadas = historicoPedidos.filter(p => p.status === "ACEITO");
    const somaUnidades = comprasAprovadas.reduce((acc, p) => acc + (p.quantidade || 0), 0);
    const somaReais = comprasAprovadas.reduce((acc, p) => acc + Number(p.valorTotal || 0), 0);

    comprasBadge.textContent = comprasAprovadas.length;
    totalItensComprados.textContent = `${somaUnidades} un.`;
    valorTotalGasto.textContent = formatarMoeda(somaReais);

    const listaExibida = historicoPedidos
        .filter(p => filtroComprasAtual === "TODOS" ? true : p.status === filtroComprasAtual)
        .slice()
        .reverse();

    if (listaExibida.length === 0) {
        purchasesList.innerHTML = `
            <div class="purchase-card">
                <p style="color: var(--text-muted);">Nenhum registro encontrado neste filtro.</p>
            </div>
        `;
        return;
    }

    purchasesList.innerHTML = listaExibida.map(p => {
        const meta = obterMetaVisual(p.item);
        const aprovado = p.status === "ACEITO";
        const pendente = p.status === "PENDENTE_ESTOQUE";
        const pillClass = aprovado ? "in-stock" : (pendente ? "pending-stock" : "out-stock");
        const pillText = aprovado
            ? "✔ Compra Confirmada"
            : (pendente ? "⏳ Pendente (Fallback de Estoque)" : "✖ Cancelado (Sem Estoque)");
        const total = Number(p.valorTotal || 0);
        const unitario = p.quantidade > 0 ? total / p.quantidade : 0;

        return `
            <div class="purchase-card">
                <div class="purchase-left">
                    <div class="purchase-icon">${meta.icone}</div>
                    <div>
                        <div class="purchase-title">${p.item}</div>
                        <div class="purchase-meta">
                            Quantidade comprada: <strong>${p.quantidade} unidade(s)</strong> &bull; Código: <code>${p.id}</code>
                        </div>
                    </div>
                </div>

                <div class="purchase-right">
                    <div class="purchase-price-col">
                        <div class="purchase-total">${pendente ? "A calcular" : formatarMoeda(total)}</div>
                        <div class="purchase-unit">${pendente ? "Aguardando estoque" : `${formatarMoeda(unitario)} cada`}</div>
                    </div>
                    <span class="stock-pill ${pillClass}">
                        ${pillText}
                    </span>
                </div>
            </div>
        `;
    }).join("");
}

document.querySelectorAll(".filter-btn").forEach(btn => {
    btn.addEventListener("click", () => {
        document.querySelectorAll(".filter-btn").forEach(b => b.classList.remove("active"));
        btn.classList.add("active");
        filtroComprasAtual = btn.dataset.filter;
        renderizarCompras();
    });
});

document.getElementById("btnRefreshPurchases").addEventListener("click", carregarCompras);

// 5. Cadastrar / Repor Estoque
document.getElementById("produtoForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const item = document.getElementById("produtoItem").value.trim();
    const preco = parseFloat(document.getElementById("produtoPreco").value);
    const quantidade = parseInt(document.getElementById("produtoQuantidade").value, 10);

    const res = await chamarGateway("POST", "/produtos", { item, quantidade, preco });
    if (res.ok) {
        mostrarToast(`📦 Produto "${item}" salvo no banco (${formatarMoeda(preco)})!`);
        document.getElementById("produtoItem").value = "";
        await carregarCatalogo();
        navegarPara("vitrine");
    } else {
        mostrarToast(`Erro ao cadastrar produto (HTTP ${res.status}).`, "error");
    }
});

// 6. Modal Discreto do Professor (Ícone no Canto Inferior Direito)
document.getElementById("btnToggleDevModal").addEventListener("click", () => {
    devModal.style.display = "flex";
});

document.getElementById("btnCloseDevModal").addEventListener("click", () => {
    devModal.style.display = "none";
});

devModal.addEventListener("click", (e) => {
    if (e.target === devModal) devModal.style.display = "none";
});

document.getElementById("btnTest401NoToken").addEventListener("click", async () => {
    const res = await chamarGateway("POST", "/pedidos", { item: "notebook", quantidade: 1 }, "");
    mostrarToast(`Teste Sem Token ➔ Gateway retornou HTTP ${res.status} (Unauthorized)`, "error");
});

document.getElementById("btnTest401BadToken").addEventListener("click", async () => {
    const res = await chamarGateway("POST", "/pedidos", { item: "notebook", quantidade: 1 }, "token.invalido.adulterado");
    mostrarToast(`Teste Token Falso ➔ Gateway retornou HTTP ${res.status} (Unauthorized)`, "error");
});

document.getElementById("btnTest400Invalid").addEventListener("click", async () => {
    const res = await chamarGateway("POST", "/pedidos", { item: "", quantidade: 0 });
    mostrarToast(`Teste Dados Inválidos ➔ Gateway retornou HTTP ${res.status} (Bad Request)`, "error");
});

document.getElementById("btnClearLog").addEventListener("click", () => {
    httpInspector.innerHTML = `<div class="inspector-placeholder">Log limpo.</div>`;
});

// Inicializa carrinho vazio
renderizarCarrinho();
