  // ================= MOCK DATA (Matching User's Screenshot) =================
  const ARTWORKS = {
    portrait: {
      title: '乘骑',
      author: '上天入地小白狼',
      bookmarks: 1370,
      pages: 3,
      dim: '1800×2546',
      id: '138211772',
      ratio: 1800 / 2546,
      tags: ['白发', '兽耳', '机甲少女', '明日方舟', '原创', '紫瞳'],
      palette: ['#c9c2f5', '#7f72b8', '#2f294a', '#b6d27a']
    },
    square: {
      title: '抚云间 · 午后茶会',
      author: '上天入地小白狼',
      bookmarks: 2840,
      pages: 1,
      dim: '2000×2000',
      id: '138219044',
      ratio: 1,
      tags: ['白面鸮', '明日方舟', '抚云间', '厚涂', '治愈'],
      palette: ['#d2ee93', '#7ea86d', '#243628', '#e6d8a2']
    },
    landscape: {
      title: '星轨观测站的黄昏',
      author: '上天入地小白狼',
      bookmarks: 5120,
      pages: 2,
      dim: '2560×1440',
      id: '138224810',
      ratio: 2560 / 1440,
      tags: ['背景', '科幻', '黄昏', '壁纸', '光影', '原创'],
      palette: ['#82c5c0', '#3d6b82', '#1c2838', '#f2b880']
    }
  };

  const RELATED_WORKS = [
    { title: '夜巡者', c1: '#7e6bc4', c2: '#2d244d', badge: '2P' },
    { title: '银狼轻装', c1: '#59988f', c2: '#1d3835', badge: '1P' },
    { title: '苍穹之下', c1: '#95b858', c2: '#2f3d1a', badge: '4P' },
    { title: '雪原狐影', c1: '#c788a2', c2: '#422331', badge: '1P' },
    { title: '星海回响', c1: '#6e9bc9', c2: '#1f3147', badge: '3P' },
    { title: '机械羽翼', c1: '#c49b5a', c2: '#3f3016', badge: '1P' }
  ];

  let COMMENTS = [
    { user: '清风拂晓', color: '#b6d27a', text: '这个仰视构图和光影质感太顶了，衣服材质画得真细腻！' },
    { user: 'Mika_99', color: '#a0d0c7', text: '表情好可爱！！3P 差分直接收藏了' },
    { user: '白鸮观测员', color: '#d7c2ff', text: '配色好舒服，紫灰调配冷白发永远的神' },
    { user: 'KuroNeko', color: '#f0c28b', text: '老师画得太快了，这张线条好利落' },
    { user: '星落长河', color: '#9ec5e6', text: '已经设成平板壁纸了，求多画点这个系列！' }
  ];

  const SCHEME_INFO = {
    A: {
      title: '方案 A · 高度预算锁定（Vertical Budget Lock）',
      desc: '取消外层整页滚动，用弹性高度配额锁死画作区上限（~36% 高度），把标题/画师/操作栏紧凑融合，确保「图 + 标签 + 相关推荐 + 评论内滚池」在任何窄侧栏（360px+）里 100% 一屏见全。',
      pills: [
        { text: '✓ 零外层滚动', type: 'good' },
        { text: '✓ 极窄侧栏友好 (360px+)', type: 'good' },
        { text: '仅评论区独立内滚', type: '' }
      ]
    },
    B: {
      title: '方案 B · 上区 L 型非对称分栏（推荐默认 · 专治竖图）',
      desc: '遇到竖图时，上半屏自动左右劈开：左侧完整展示竖图（不再拉爆高度），右侧紧凑排布标题、画师与快捷操作；下半屏全宽直出「作品标签 + 相关推荐 + 独立内滚评论区」。遇到横图时自动切回上下排布！',
      pills: [
        { text: '✓ 竖图高度腰斩不浪费空间', type: 'good' },
        { text: '✓ 标签 & 推荐全宽直出', type: 'good' },
        { text: '自动感知竖/横图切换', type: '' }
      ]
    },
    C: {
      title: '方案 C · 沉浸画布 + 可拖拽黄金分割仪表盘',
      desc: '上下分为「画作赏析区」和「情报控制台」，中间配 MD3E 药丸分割线（可上下实时拖拽）。默认锁在一屏全露比例；下方用 Bento 卡片将标签与 2×2 相关推荐并排，底部留出评论内滚槽。',
      pills: [
        { text: '✓ 可拖拽实时调图/信息比例', type: 'good' },
        { text: '✓ Bento 并排高信息密度', type: 'good' },
        { text: '试试拖动中间药丸横条', type: '' }
      ]
    },
    D: {
      title: '方案 D · 宽侧栏双轨展开（拖宽 ≥ 520px 自动激活）',
      desc: '把 Ptilo 侧栏可拖宽的优势发挥到极致：左轨放「大幅完整竖图 + 相关推荐」，右轨放「元信息 + 操作 + 全部标签 + 大容量独立内滚评论区」。当侧栏拖窄于 520px 时自动平滑回退到方案 B！',
      pills: [
        { text: '✓ 大图与全情报兼得', type: 'good' },
        { text: '✓ 评论区可视高度最大', type: 'good' },
        { text: '试着把侧栏拖宽到 560px+', type: '' }
      ]
    },
    LEGACY: {
      title: '当前旧版布局（痛点对照）',
      desc: '按宽度等比渲染竖图，导致单张竖图占据 60%+ 屏幕高度，外层整页滚动。作品标签只露出一行标题，相关推荐和评论完全被挤到折叠线以下，每次都要多一步滚动操作。',
      pills: [
        { text: '✕ 标签/推荐/评论被挤出首屏', type: 'warn' },
        { text: '✕ 必须滚动增加操作阻力', type: 'warn' }
      ]
    }
  };

  // ================= STATE =================
  let state = {
    scheme: 'A',
    ratioKey: 'portrait',
    sidebarWidth: 430,
    viewportHeight: 840,
    activePage: 0,
    bookmarked: true,
    watchLater: false,
    selectedTag: null,
    splitPercent: 38 // For Scheme C draggable split
  };

  // ================= SVG ARTWORK GENERATOR =================
  function generateArtSVG(art, pageIdx, compact = false) {
    const [c1, c2, c3, accent] = art.palette;
    const shift = pageIdx * 18;
    const w = art.ratio < 0.85 ? 300 : art.ratio > 1.2 ? 480 : 340;
    const h = Math.round(w / art.ratio);
    return `
      <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:100%;display:block;object-fit:contain;" preserveAspectRatio="xMidYMid meet">
        <defs>
          <linearGradient id="bg_${art.id}_${pageIdx}" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stop-color="${c1}" />
            <stop offset="52%" stop-color="${c2}" />
            <stop offset="100%" stop-color="${c3}" />
          </linearGradient>
          <radialGradient id="glow_${art.id}_${pageIdx}" cx="45%" cy="30%" r="55%">
            <stop offset="0%" stop-color="#ffffff" stop-opacity="0.55"/>
            <stop offset="100%" stop-color="${c1}" stop-opacity="0"/>
          </radialGradient>
        </defs>
        <rect width="${w}" height="${h}" fill="url(#bg_${art.id}_${pageIdx})" />
        <rect width="${w}" height="${h}" fill="url(#glow_${art.id}_${pageIdx})" />
        <!-- Stylized silhouette / expressive composition -->
        <circle cx="${w * 0.5 + shift * 0.3}" cy="${h * 0.34}" r="${Math.min(w, h) * 0.22}" fill="rgba(255,255,255,0.22)" />
        <path d="M ${w*0.18} ${h} Q ${w*0.5} ${h*0.44} ${w*0.85} ${h} Z" fill="rgba(18,20,30,0.42)" />
        <path d="M ${w*0.28} ${h*0.32} L ${w*0.42} ${h*0.12} L ${w*0.48} ${h*0.28} Z" fill="rgba(255,255,255,0.34)" />
        <path d="M ${w*0.72} ${h*0.32} L ${w*0.58} ${h*0.12} L ${w*0.52} ${h*0.28} Z" fill="rgba(255,255,255,0.34)" />
        <circle cx="${w*0.43}" cy="${h*0.35}" r="7" fill="${accent}" opacity="0.9" />
        <circle cx="${w*0.57}" cy="${h*0.35}" r="7" fill="${accent}" opacity="0.9" />
        ${compact ? '' : `
          <rect x="14" y="${h - 44}" width="112" height="26" rx="13" fill="rgba(17,20,13,0.55)" />
          <text x="26" y="${h - 27}" fill="#e3e5d8" font-size="11.5" font-weight="700" font-family="sans-serif">${art.dim} · P${pageIdx + 1}</text>
        `}
      </svg>
    `;
  }

  // ================= COMPONENT RENDERERS =================
  function renderArtStage(art, opts = {}) {
    const showPeek = art.pages > 1 && !opts.hidePeek;
    const nextIdx = (state.activePage + 1) % art.pages;
    const aspectStyle = opts.legacyTall
      ? `aspect-ratio: ${art.ratio}; width: 100%; height: auto;`
      : `height: 100%; aspect-ratio: ${art.ratio}; max-width: 100%;`;

    return `
      <div class="art-stage" style="height: ${opts.legacyTall ? 'auto' : '100%'};">
        <div class="art-carousel-row" style="${opts.legacyTall ? 'padding:0;' : ''}">
          <div class="art-main-frame" style="${aspectStyle}" onclick="nextPage()">
            ${generateArtSVG(art, state.activePage, opts.compactSvg)}
          </div>
          ${showPeek ? `
            <div class="art-peek" onclick="nextPage()" title="点击切换到下一P">
              ${generateArtSVG(art, nextIdx, true)}
            </div>
          ` : ''}
        </div>
        ${art.pages > 1 ? `<div class="page-badge">${state.activePage + 1} / ${art.pages}</div>` : ''}
        ${art.pages > 1 ? `
          <div class="page-dots">
            ${Array.from({ length: art.pages }).map((_, i) => `
              <button class="page-dot ${i === state.activePage ? 'active' : ''}" onclick="setPage(${i})"></button>
            `).join('')}
          </div>
        ` : ''}
        <button class="viewer-badge" onclick="showToast('已打开原图沉浸查看器 (${state.activePage + 1}/${art.pages})')">查看大图</button>
      </div>
    `;
  }

  function renderCompactMetaAndActions(art, dense = false) {
    return `
      <div class="md-card" style="display:flex; flex-direction:column; gap:${dense ? '6px' : '7px'}; padding:${dense ? '8px 9px' : '9px 11px'};">
        <div style="display:flex; align-items:center; justify-content:space-between; gap:8px;">
          <div class="work-title" style="font-size:${dense ? '14.5px' : '15.5px'};">${art.title}</div>
          <span class="metric-pill primary">收藏 ${art.bookmarks}</span>
        </div>
        <div class="author-row" onclick="showToast('跳转到画师：${art.author}')">
          <div class="avatar">狼</div>
          <div style="min-width:0; flex:1;">
            <div class="author-name">${art.author}</div>
            ${dense ? '' : `<div class="author-sub">查看画师全部作品与简介</div>`}
          </div>
          <span style="color:var(--md-on-surface-variant); font-size:12px;">›</span>
        </div>
        <div class="metrics-row">
          <span class="metric-pill secondary">${art.pages}P</span>
          <span class="metric-pill">${art.dim}</span>
          <span class="metric-pill">#${art.id}</span>
        </div>
      </div>
      <div class="action-row">
        <button class="btn-primary" onclick="showToast('开始下载原图 (${art.pages}P)')">⬇ 下载原图 (${art.pages}P)</button>
        <button class="btn-bookmark ${state.bookmarked ? 'checked' : ''}" onclick="toggleBookmark()">
          ${state.bookmarked ? '♥ 已收藏' : '♡ 收藏'}
        </button>
        <button class="btn-icon-tonal ${state.watchLater ? 'active' : ''}" title="稍后再看" onclick="toggleWatchLater()">🔖</button>
        <button class="btn-icon-tonal" title="外部打开" onclick="showToast('外部程序 / 浏览器打开')">↗</button>
      </div>
    `;
  }

  function renderTagsSection(art, compactCard = false) {
    const inner = `
      <div class="section-head">
        <span class="section-title"><span class="accent-bar"></span>作品标签</span>
        <span class="count-pill">${art.tags.length}</span>
      </div>
      <div class="tags-wrap">
        ${art.tags.map(t => `
          <button class="tag-chip ${state.selectedTag === t ? 'selected' : ''}" onclick="selectTag('${t}')"># ${t}</button>
        `).join('')}
      </div>
    `;
    return compactCard ? `<div class="md-card" style="padding:8px 9px;">${inner}</div>` : `<div>${inner}</div>`;
  }

  function renderRelatedSection(opts = {}) {
    return `
      <div>
        <div class="section-head">
          <span class="section-title"><span class="accent-bar sec"></span>相关作品推荐</span>
          <span class="count-pill">${RELATED_WORKS.length}</span>
        </div>
        <div class="related-strip">
          ${RELATED_WORKS.map(r => `
            <div class="related-card" style="${opts.cardWidth ? `width:${opts.cardWidth}px;` : ''}" onclick="showToast('切换到相关作品：${r.title}')">
              <div class="related-thumb" style="height:${opts.thumbH || 60}px; background:linear-gradient(135deg, ${r.c1}, ${r.c2});">
                <span style="position:absolute; top:4px; right:4px; font-size:9px; font-weight:700; padding:1px 5px; border-radius:99px; background:rgba(17,20,13,0.72); color:#e3e5d8;">${r.badge}</span>
              </div>
              <div class="related-label">${r.title}</div>
            </div>
          `).join('')}
        </div>
      </div>
    `;
  }

  function renderCommentsBox(extraClass = '') {
    return `
      <div class="comments-box ${extraClass}">
        <div class="section-head" style="margin-bottom:5px;">
          <span class="section-title"><span class="accent-bar ter"></span>评论（独立内滚）</span>
          <span class="count-pill">${COMMENTS.length} 条 · 可滚</span>
        </div>
        <div class="comments-scroll-list">
          ${COMMENTS.map(c => `
            <div class="comment-item">
              <div class="comment-avatar" style="background:${c.color};">${c.user.slice(0,1)}</div>
              <div style="min-width:0; flex:1;">
                <div class="comment-user">${c.user}</div>
                <div class="comment-text">${c.text}</div>
              </div>
            </div>
          `).join('')}
        </div>
        <form class="comment-input-row" onsubmit="postComment(event)">
          <input class="comment-input" id="commentInput" type="text" placeholder="发表评论..." />
          <button class="comment-send" type="submit">发送</button>
        </form>
      </div>
    `;
  }

  // ================= MAIN RENDER =================
  function render() {
    const art = ARTWORKS[state.ratioKey];
    const body = document.getElementById('inspectorBody');
    const banner = document.getElementById('schemeBanner');
    const pane = document.getElementById('inspectorPane');
    const frame = document.getElementById('desktopFrame');

    pane.style.width = `${state.sidebarWidth}px`;
    frame.style.height = `${state.viewportHeight}px`;

    // Determine effective scheme (D auto-falls back to B if sidebar < 520px)
    const isDualRailActive = state.scheme === 'D' && state.sidebarWidth >= 520;
    const effectiveScheme = (state.scheme === 'D' && !isDualRailActive) ? 'B' : state.scheme;

    // Update Banner
    const info = SCHEME_INFO[state.scheme];
    let fallbackNote = '';
    if (state.scheme === 'D' && !isDualRailActive) {
      fallbackNote = ` <strong style="color:#d2ee93;">（当前宽度 ${state.sidebarWidth}px < 520px，已自动响应回退为方案 B，向右拖宽即可触发双轨！）</strong>`;
    }
    banner.innerHTML = `
      <div class="scheme-banner-left">
        <div class="scheme-banner-title">${info.title}</div>
        <div class="scheme-banner-desc">${info.desc}${fallbackNote}</div>
      </div>
      <div class="status-pills">
        ${info.pills.map(p => `<span class="status-pill ${p.type}">${p.text}</span>`).join('')}
      </div>
    `;

    // Toggle outer scroll class
    body.classList.toggle('allow-outer-scroll', effectiveScheme === 'LEGACY');

    if (effectiveScheme === 'A') {
      body.innerHTML = `
        <div class="layout-a">
          <div class="art-zone">${renderArtStage(art)}</div>
          <div class="meta-zone">${renderCompactMetaAndActions(art, true)}</div>
          <div class="tags-zone">${renderTagsSection(art)}</div>
          <div class="related-zone">${renderRelatedSection({ thumbH: 56 })}</div>
          ${renderCommentsBox('comments-zone')}
        </div>
      `;
    } else if (effectiveScheme === 'B') {
      const isLandscape = state.ratioKey === 'landscape';
      body.innerHTML = `
        <div class="layout-b ${isLandscape ? 'is-landscape' : ''}">
          <div class="top-split">
            ${renderArtStage(art, { hidePeek: !isLandscape && state.sidebarWidth < 460, compactSvg: !isLandscape })}
            <div class="right-meta-col">
              ${isLandscape ? renderCompactMetaAndActions(art, true) : `
                <div class="md-card" style="display:flex; flex-direction:column; gap:7px; flex:1; justify-content:space-between;">
                  <div>
                    <div class="work-title" style="font-size:15.5px; margin-bottom:6px;">${art.title}</div>
                    <div class="author-row" onclick="showToast('跳转到画师：${art.author}')">
                      <div class="avatar">狼</div>
                      <div style="min-width:0; flex:1;">
                        <div class="author-name">${art.author}</div>
                        <div class="author-sub">全部作品 ›</div>
                      </div>
                    </div>
                  </div>
                  <div class="metrics-row">
                    <span class="metric-pill primary">收藏 ${art.bookmarks}</span>
                    <span class="metric-pill secondary">${art.pages}P</span>
                    <span class="metric-pill">${art.dim}</span>
                  </div>
                  <div style="display:flex; flex-direction:column; gap:6px;">
                    <button class="btn-primary" style="width:100%; height:34px;" onclick="showToast('开始下载原图 (${art.pages}P)')">⬇ 下载原图 (${art.pages}P)</button>
                    <div class="action-row">
                      <button class="btn-bookmark ${state.bookmarked ? 'checked' : ''}" style="flex:1; justify-content:center; height:32px;" onclick="toggleBookmark()">
                        ${state.bookmarked ? '♥ 已收藏' : '♡ 收藏'}
                      </button>
                      <button class="btn-icon-tonal ${state.watchLater ? 'active' : ''}" style="width:32px; height:32px;" onclick="toggleWatchLater()">🔖</button>
                      <button class="btn-icon-tonal" style="width:32px; height:32px;" onclick="showToast('外部打开')">↗</button>
                    </div>
                  </div>
                </div>
              `}
            </div>
          </div>
          <div class="mid-bento">
            ${renderTagsSection(art)}
            ${renderRelatedSection({ thumbH: 60 })}
          </div>
          ${renderCommentsBox('comments-zone')}
        </div>
      `;
    } else if (effectiveScheme === 'C') {
      body.innerHTML = `
        <div class="layout-c" id="layoutC">
          <div class="c-top" style="flex: 0 0 ${state.splitPercent}%;">
            ${renderArtStage(art)}
          </div>
          <div class="split-divider" id="splitDivider" title="上下拖拽调节画作与信息区比例">
            <span class="split-hint">⇅ 拖拽调比例</span>
            <div class="split-divider-pill"></div>
            <span class="split-hint">${Math.round(state.splitPercent)}% / ${Math.round(100 - state.splitPercent)}%</span>
          </div>
          <div class="c-bottom">
            <div class="md-card" style="padding:7px 10px; display:flex; align-items:center; justify-content:space-between; gap:8px; flex-shrink:0;">
              <div style="display:flex; align-items:center; gap:8px; min-width:0;">
                <div class="avatar">狼</div>
                <div style="min-width:0;">
                  <div class="work-title" style="font-size:14px;">${art.title} <span style="font-size:11px; color:var(--md-primary); font-weight:600;">· ${art.author}</span></div>
                  <div style="font-size:10.5px; color:var(--md-on-surface-variant);">收藏 ${art.bookmarks} · ${art.pages}P · ${art.dim}</div>
                </div>
              </div>
              <div class="action-row">
                <button class="btn-icon-tonal" style="background:var(--md-primary); color:var(--md-on-primary);" title="下载原图" onclick="showToast('下载原图 (${art.pages}P)')">⬇</button>
                <button class="btn-icon-tonal ${state.bookmarked ? 'active' : ''}" style="${state.bookmarked ? 'background:var(--md-tertiary-container); color:var(--md-on-tertiary-container);' : ''}" title="收藏" onclick="toggleBookmark()">${state.bookmarked ? '♥' : '♡'}</button>
                <button class="btn-icon-tonal ${state.watchLater ? 'active' : ''}" title="稍后再看" onclick="toggleWatchLater()">🔖</button>
              </div>
            </div>

            <div class="c-bento-row">
              ${renderTagsSection(art, true)}
              <div class="md-card" style="padding:8px 9px;">
                <div class="section-head" style="margin-bottom:5px;">
                  <span class="section-title"><span class="accent-bar sec"></span>相关推荐</span>
                  <span class="count-pill">${RELATED_WORKS.length}</span>
                </div>
                <div class="c-related-grid">
                  ${RELATED_WORKS.slice(0, 4).map(r => `
                    <div class="c-related-mini" style="background:linear-gradient(135deg, ${r.c1}, ${r.c2});" onclick="showToast('切换到相关作品：${r.title}')">
                      <span style="position:absolute; bottom:3px; left:5px; font-size:9.5px; font-weight:700; color:#fff; text-shadow:0 1px 3px rgba(0,0,0,0.8);">${r.title}</span>
                    </div>
                  `).join('')}
                </div>
              </div>
            </div>

            ${renderCommentsBox('')}
          </div>
        </div>
      `;
      bindSchemeCDrag();
    } else if (effectiveScheme === 'D') {
      body.innerHTML = `
        <div class="layout-d">
          <div class="rail-left">
            <div class="rail-art">${renderArtStage(art)}</div>
            <div class="rail-related">${renderRelatedSection({ thumbH: 64, cardWidth: 84 })}</div>
          </div>
          <div class="rail-right">
            ${renderCompactMetaAndActions(art, true)}
            ${renderTagsSection(art, true)}
            ${renderCommentsBox('rail-comments')}
          </div>
        </div>
      `;
    } else {
      // LEGACY comparison
      body.innerHTML = `
        <div class="layout-legacy">
          <div>${renderArtStage(art, { legacyTall: true })}</div>
          ${renderCompactMetaAndActions(art, false)}
          <div class="legacy-fold-marker">
            <span>▲ 以上占满首屏</span>
            <span>▼ 以下全部被挤出可视区域，需滚动</span>
          </div>
          ${renderTagsSection(art)}
          ${renderRelatedSection({ thumbH: 72 })}
          ${renderCommentsBox('')}
        </div>
      `;
    }
  }

  // ================= INTERACTIONS =================
  function nextPage() {
    const art = ARTWORKS[state.ratioKey];
    if (art.pages <= 1) return;
    state.activePage = (state.activePage + 1) % art.pages;
    render();
  }

  function setPage(idx) {
    state.activePage = idx;
    render();
  }

  function toggleBookmark() {
    state.bookmarked = !state.bookmarked;
    showToast(state.bookmarked ? '已加入收藏' : '已取消收藏');
    render();
  }

  function toggleWatchLater() {
    state.watchLater = !state.watchLater;
    showToast(state.watchLater ? '已加入稍后再看' : '已移出稍后再看');
    render();
  }

  function selectTag(tag) {
    state.selectedTag = state.selectedTag === tag ? null : tag;
    showToast(`点击标签：#${tag}（零滚动直达搜索）`);
    render();
  }

  function postComment(e) {
    e.preventDefault();
    const input = document.getElementById('commentInput');
    const val = input.value.trim();
    if (!val) return;
    COMMENTS.unshift({ user: '我 (明澈)', color: '#d2ee93', text: val });
    showToast('评论已发送');
    render();
  }

  let toastTimer = null;
  function showToast(msg) {
    const el = document.getElementById('toast');
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 1800);
  }

  // Scheme C vertical split drag
  function bindSchemeCDrag() {
    const divider = document.getElementById('splitDivider');
    const container = document.getElementById('layoutC');
    if (!divider || !container) return;

    divider.onmousedown = (e) => {
      e.preventDefault();
      divider.classList.add('dragging');
      const rect = container.getBoundingClientRect();
      const onMove = (ev) => {
        const pct = ((ev.clientY - rect.top) / rect.height) * 100;
        state.splitPercent = Math.max(22, Math.min(58, pct));
        render();
      };
      const onUp = () => {
        divider.classList.remove('dragging');
        window.removeEventListener('mousemove', onMove);
        window.removeEventListener('mouseup', onUp);
      };
      window.addEventListener('mousemove', onMove);
      window.addEventListener('mouseup', onUp);
    };
  }

  // Sidebar width edge drag
  (function initSidebarResize() {
    const handle = document.getElementById('resizeHandle');
    const slider = document.getElementById('widthSlider');
    const valEl = document.getElementById('widthVal');
    handle.onmousedown = (e) => {
      e.preventDefault();
      handle.classList.add('dragging');
      const startX = e.clientX;
      const startW = state.sidebarWidth;
      const onMove = (ev) => {
        const nextW = Math.max(360, Math.min(680, startW + (startX - ev.clientX)));
        state.sidebarWidth = Math.round(nextW);
        slider.value = state.sidebarWidth;
        valEl.textContent = `${state.sidebarWidth}px`;
        render();
      };
      const onUp = () => {
        handle.classList.remove('dragging');
        window.removeEventListener('mousemove', onMove);
        window.removeEventListener('mouseup', onUp);
      };
      window.addEventListener('mousemove', onMove);
      window.addEventListener('mouseup', onUp);
    };
  })();

  // Mock Masonry Background Feed
  (function renderMockFeed() {
    const items = [
      { title: '乘骑', c1: '#c9c2f5', c2: '#3f3666', selected: true },
      { title: '白面鸮 · 抚云间', c1: '#b6d27a', c2: '#2d3f1d' },
      { title: '雨夜霓虹', c1: '#68a6b8', c2: '#1b313a' },
      { title: '月下白狐', c1: '#d9a1b8', c2: '#462635' },
      { title: '晨雾山谷', c1: '#8db888', c2: '#233622' },
      { title: '机甲工坊', c1: '#bfa26b', c2: '#3a301c' },
      { title: '夏日汽水', c1: '#7ab8d9', c2: '#1d3747' },
      { title: '星辰轨迹', c1: '#9c8bd9', c2: '#2b2447' }
    ];
    document.getElementById('mockMasonry').innerHTML = items.map(it => `
      <div class="mock-card ${it.selected ? 'selected' : ''}">
        <div class="mock-card-img" style="background:linear-gradient(145deg, ${it.c1}, ${it.c2});"></div>
        <div class="mock-card-meta">${it.title}</div>
      </div>
    `).join('');
  })();

  // Control Listeners
  document.querySelectorAll('#schemeSwitcher .seg-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#schemeSwitcher .seg-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.scheme = btn.dataset.scheme;
      // Helpful auto-width nudge when switching to D so user sees dual-rail immediately
      if (state.scheme === 'D' && state.sidebarWidth < 540) {
        state.sidebarWidth = 560;
        document.getElementById('widthSlider').value = 560;
        document.getElementById('widthVal').textContent = '560px';
      }
      render();
    });
  });

  document.querySelectorAll('#ratioSwitcher .seg-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#ratioSwitcher .seg-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.ratioKey = btn.dataset.ratio;
      state.activePage = 0;
      render();
    });
  });

  document.getElementById('widthSlider').addEventListener('input', (e) => {
    state.sidebarWidth = Number(e.target.value);
    document.getElementById('widthVal').textContent = `${state.sidebarWidth}px`;
    render();
  });

  document.getElementById('heightSlider').addEventListener('input', (e) => {
    state.viewportHeight = Number(e.target.value);
    document.getElementById('heightVal').textContent = `${state.viewportHeight}px`;
    render();
  });

  // Initial Render
  render();
