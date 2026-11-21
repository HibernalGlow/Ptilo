  // ================= MOCK ARTWORKS =================
  const ARTWORKS = {
    portrait3p: {
      title: '乘骑', author: '上天入地小白狼', bookmarks: 1370,
      pages: 3, w: 1800, h: 2546, id: '138211772',
      tags: ['白发', '兽耳', '机甲少女', '明日方舟', '原创', '紫瞳'],
      palette: ['#c9c2f5', '#7f72b8', '#2f294a', '#b6d27a']
    },
    portrait1p: {
      title: '雪夜守望', author: '上天入地小白狼', bookmarks: 2190,
      pages: 1, w: 1600, h: 2400, id: '138214102',
      tags: ['厚涂', '雪景', '冷色调', '少女', '原创'],
      palette: ['#a9c8f0', '#5376a8', '#1b2840', '#d2ee93']
    },
    tall1p: {
      title: '高塔坠落 · 竖构图', author: '上天入地小白狼', bookmarks: 3410,
      pages: 1, w: 1000, h: 2200, id: '138218890',
      tags: ['超长竖图', '建筑', '仰视', '氛围感', '原创'],
      palette: ['#e8c6a0', '#9e6b54', '#2c1e1c', '#b6d27a']
    },
    square1p: {
      title: '抚云间 · 午后茶会', author: '上天入地小白狼', bookmarks: 2840,
      pages: 1, w: 2000, h: 2000, id: '138219044',
      tags: ['白面鸮', '明日方舟', '抚云间', '厚涂', '治愈'],
      palette: ['#d2ee93', '#7ea86d', '#243628', '#e6d8a2']
    },
    landscape2p: {
      title: '星轨观测站的黄昏', author: '上天入地小白狼', bookmarks: 5120,
      pages: 2, w: 2560, h: 1440, id: '138224810',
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
    { user: '清风拂晓', time: '12 分钟前', color: '#b6d27a', text: '这个仰视构图和光影质感太顶了，衣服材质画得真细腻！' },
    { user: 'Mika_99', time: '28 分钟前', color: '#a0d0c7', text: '表情好可爱！！3P 差分直接收藏了' },
    { user: '白鸮观测员', time: '1 小时前', color: '#d7c2ff', text: '配色好舒服，紫灰调配冷白发永远的神' },
    { user: 'KuroNeko', time: '2 小时前', color: '#f0c28b', text: '老师画得太快了，这张线条好利落' },
    { user: '星落长河', time: '3 小时前', color: '#9ec5e6', text: '已经设成平板壁纸了，求多画点这个系列！' },
    { user: 'Aether_04', time: '5 小时前', color: '#e3a8c5', text: '细节放大看完全不糊，背景氛围也很棒，已一键原图下载。' },
    { user: '南风知意', time: '昨天', color: '#c4d998', text: '这种构图放到侧栏看如果能自动去黑边就太爽了。' }
  ];

  let state = {
    artKey: 'portrait3p',
    sidebarWidth: 440,
    viewportHeight: 840,
    activePage: 0,
    bookmarked: true,
    watchLater: false,
    selectedTag: null,
    topologyLock: null, // null = Auto Solver
    lowerStyle: 'stacked', // 'stacked' | 'bento'
    multiMode: 'auto', // 'auto' | 'single'
    userTopHeightRatio: null, // Scheme C draggable override
    fullCommentsOpen: false
  };

  // =========================================================================
  // CORE ALGORITHM: Zero-Letterbox Constrained Area-Maximization Solver
  // =========================================================================
  function solveOptimalLayout(W, H, art) {
    const padX = 20;
    const padY = 18;
    const headerH = 44;
    const innerW = Math.max(300, W - padX);
    const innerH = Math.max(520, H - headerH - padY);
    const r = art.w / art.h; // Natural aspect ratio of a single page
    const gap = 8;

    // Guaranteed minimum heights for lower modules (Tags + Related + Comments min + divider)
    const tagsH = state.lowerStyle === 'bento' ? 116 : 56;
    const relatedH = state.lowerStyle === 'bento' ? 0 : 94;
    const minCommentsH = 104;
    const dividerH = 16;
    const lowerMinBase = tagsH + relatedH + minCommentsH + dividerH + 18;
    const compactMetaH = 106; // Used when Meta is below media

    const candidates = [];

    // -----------------------------------------------------------------------
    // Topology 1: L_SPLIT_TOP (Scheme B + C)
    // Top band = [Media (w_m × h_t) | Meta+Actions (innerW - w_m - gap × h_t)]
    // Analytically solve w_m = h_t * r so Fill Efficiency ≈ 100% (Zero Black Bars!)
    // -----------------------------------------------------------------------
    {
      const minMetaW = 162;
      const maxMediaW = innerW - minMetaW - gap;
      const minMediaW = Math.max(118, innerW * 0.30);
      const maxTopH = Math.max(195, innerH - lowerMinBase);
      const targetTopH = state.userTopHeightRatio
        ? Math.max(175, Math.min(maxTopH, innerH * state.userTopHeightRatio))
        : Math.min(maxTopH, Math.max(210, innerH * 0.43));

      // Exact zero-letterbox width for targetTopH:
      let idealW = targetTopH * r;
      let slotW = Math.max(minMediaW, Math.min(maxMediaW, idealW));
      // Re-clamp slotH to eliminate top/bottom black bars if width hit maxMediaW!
      let slotH = Math.min(targetTopH, slotW / r);
      // If user dragged taller and slotW < maxMediaW, it already fits cleanly
      if (slotH < 175) slotH = Math.min(targetTopH, 175);

      const dispW = Math.min(slotW, slotH * r);
      const dispH = dispW / r;
      const fillEfficiency = (dispW * dispH) / (slotW * slotH);
      const areaNorm = (dispW * dispH) / (innerW * innerH);
      const metaW = innerW - slotW - gap;
      const feasible = metaW >= minMetaW && r <= 1.25;

      // Score: prioritize high fillEfficiency (zero black bars) + large areaNorm + balanced split
      const score = feasible
        ? (areaNorm * 1.45 + fillEfficiency * 0.65 + (r < 0.9 ? 0.16 : 0))
        : -1;

      candidates.push({
        id: 'L_SPLIT_TOP',
        name: 'L 型贴合分栏 (B+C)',
        shortDesc: '左图按比例精确算宽 + 右侧元信息',
        feasible,
        slotW: Math.round(slotW),
        slotH: Math.round(slotH),
        dispW: Math.round(dispW),
        dispH: Math.round(dispH),
        fillEfficiency,
        areaNorm,
        pagesVisible: 1,
        score
      });
    }

    // -----------------------------------------------------------------------
    // Topology 2: MULTI_SPREAD_TOP (2-Page Side-by-Side Spread for Multi-Page Portrait)
    // Putting 2 portrait pages side-by-side doubles effective aspect ratio (r_eff ≈ 2*r)!
    // Fits full-width top band with near-100% fill and zero black bars!
    // -----------------------------------------------------------------------
    {
      const allowSpread = art.pages >= 2 && state.multiMode === 'auto' && r < 1.05;
      const spreadGap = 5;
      const effectiveR = (2 * r); // 2 pages side by side
      const maxTopH = Math.max(150, innerH - lowerMinBase - compactMetaH);
      const exactFullH = (innerW - spreadGap) / effectiveR;
      const slotH = state.userTopHeightRatio
        ? Math.max(150, Math.min(maxTopH, innerH * state.userTopHeightRatio))
        : Math.max(155, Math.min(maxTopH, exactFullH));
      const slotW = innerW;

      const tileMaxW = (slotW - spreadGap) / 2;
      const dispTileW = Math.min(tileMaxW, slotH * r);
      const dispTileH = dispTileW / r;
      const totalImgArea = 2 * dispTileW * dispTileH;
      const fillEfficiency = totalImgArea / (slotW * slotH);
      const areaNorm = totalImgArea / (innerW * innerH);
      const feasible = allowSpread && slotH >= 150;

      const score = feasible
        ? (areaNorm * 1.45 + fillEfficiency * 0.70 + 0.12) // Bonus for zero-click viewing 2 pages at once
        : -1;

      candidates.push({
        id: 'MULTI_SPREAD_TOP',
        name: '双页无黑边拼幅',
        shortDesc: '多P竖图并排双页，画幅自然成横比',
        feasible,
        slotW: Math.round(slotW),
        slotH: Math.round(slotH),
        dispW: Math.round(dispTileW * 2),
        dispH: Math.round(dispTileH),
        fillEfficiency,
        areaNorm,
        pagesVisible: 2,
        score
      });
    }

    // -----------------------------------------------------------------------
    // Topology 3: FULL_TOP_STACK (Full-Width Exact-Ratio Top Band)
    // Best for Landscape (and Square on narrow panes) where width/r fits comfortably!
    // -----------------------------------------------------------------------
    {
      const maxTopH = Math.max(150, innerH - lowerMinBase - compactMetaH);
      const exactH = innerW / r;
      const slotH = state.userTopHeightRatio
        ? Math.max(145, Math.min(maxTopH, innerH * state.userTopHeightRatio))
        : Math.max(145, Math.min(maxTopH, exactH));
      const slotW = innerW;

      const dispW = Math.min(slotW, slotH * r);
      const dispH = dispW / r;
      const fillEfficiency = (dispW * dispH) / (slotW * slotH);
      const areaNorm = (dispW * dispH) / (innerW * innerH);
      const feasible = true;

      const score = areaNorm * 1.45 + fillEfficiency * 0.65 + (r >= 1.15 ? 0.15 : 0);

      candidates.push({
        id: 'FULL_TOP_STACK',
        name: '全宽等比画幅',
        shortDesc: '全宽按原图比例精确算高，横图零黑边',
        feasible,
        slotW: Math.round(slotW),
        slotH: Math.round(slotH),
        dispW: Math.round(dispW),
        dispH: Math.round(dispH),
        fillEfficiency,
        areaNorm,
        pagesVisible: 1,
        score
      });
    }

    // -----------------------------------------------------------------------
    // Topology 4: DUAL_RAIL (Wide Sidebar >= 520px)
    // Left Rail: [Exact-Fit Media + Related], Right Rail: [Meta + Tags + Comments]
    // -----------------------------------------------------------------------
    {
      const feasible = innerW >= 500;
      const rightMinW = 225;
      const maxLeftW = innerW - rightMinW - gap;
      const availMediaH = innerH - 102; // Leave room for Related strip under media
      // Exact width that fits availMediaH without black bars
      let idealLeftW = availMediaH * r;
      let leftW = Math.max(innerW * 0.44, Math.min(maxLeftW, idealLeftW));
      let slotH = Math.min(availMediaH, leftW / r);

      const dispW = Math.min(leftW, slotH * r);
      const dispH = dispW / r;
      const fillEfficiency = (dispW * dispH) / (leftW * slotH);
      const areaNorm = (dispW * dispH) / (innerW * innerH);

      const score = feasible
        ? (areaNorm * 1.50 + fillEfficiency * 0.65 + 0.10)
        : -1;

      candidates.push({
        id: 'DUAL_RAIL',
        name: '宽屏双轨模块化',
        shortDesc: '左轨大图+推荐，右轨元信息+标签+评论',
        feasible,
        slotW: Math.round(leftW),
        slotH: Math.round(slotH),
        dispW: Math.round(dispW),
        dispH: Math.round(dispH),
        fillEfficiency,
        areaNorm,
        pagesVisible: 1,
        score
      });
    }

    // Pick winner (or locked topology if feasible)
    const sorted = [...candidates].sort((a, b) => b.score - a.score);
    let winner = sorted[0];
    if (state.topologyLock) {
      const locked = candidates.find(c => c.id === state.topologyLock && c.feasible);
      if (locked) winner = locked;
    }

    return { winner, candidates, innerW, innerH };
  }

  // ================= SVG ART GENERATOR =================
  function generateArtSVG(art, pageIdx, labelOverride = null) {
    const [c1, c2, c3, accent] = art.palette;
    const shift = pageIdx * 16;
    const w = 360;
    const h = Math.round(w / (art.w / art.h));
    const badge = labelOverride || `P${pageIdx + 1}`;
    return `
      <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:100%;display:block;" preserveAspectRatio="xMidYMid slice">
        <defs>
          <linearGradient id="g_${art.id}_${pageIdx}" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stop-color="${c1}" />
            <stop offset="55%" stop-color="${c2}" />
            <stop offset="100%" stop-color="${c3}" />
          </linearGradient>
          <radialGradient id="gl_${art.id}_${pageIdx}" cx="45%" cy="28%" r="55%">
            <stop offset="0%" stop-color="#ffffff" stop-opacity="0.52"/>
            <stop offset="100%" stop-color="${c1}" stop-opacity="0"/>
          </radialGradient>
        </defs>
        <rect width="${w}" height="${h}" fill="url(#g_${art.id}_${pageIdx})" />
        <rect width="${w}" height="${h}" fill="url(#gl_${art.id}_${pageIdx})" />
        <circle cx="${w*0.5 + shift*0.3}" cy="${h*0.34}" r="${Math.min(w,h)*0.22}" fill="rgba(255,255,255,0.22)" />
        <path d="M ${w*0.14} ${h} Q ${w*0.5} ${h*0.42} ${w*0.86} ${h} Z" fill="rgba(16,18,28,0.44)" />
        <path d="M ${w*0.28} ${h*0.32} L ${w*0.42} ${h*0.12} L ${w*0.48} ${h*0.28} Z" fill="rgba(255,255,255,0.34)" />
        <path d="M ${w*0.72} ${h*0.32} L ${w*0.58} ${h*0.12} L ${w*0.52} ${h*0.28} Z" fill="rgba(255,255,255,0.34)" />
        <circle cx="${w*0.43}" cy="${h*0.35}" r="7" fill="${accent}" opacity="0.92" />
        <circle cx="${w*0.57}" cy="${h*0.35}" r="7" fill="${accent}" opacity="0.92" />
        <rect x="12" y="${h - 38}" width="84" height="24" rx="12" fill="rgba(17,20,13,0.58)" />
        <text x="22" y="${h - 22}" fill="#e3e5d8" font-size="11" font-weight="700" font-family="sans-serif">${art.w}×${art.h} ${badge}</text>
      </svg>
    `;
  }

  // ================= MODULAR RENDERERS =================
  function renderMediaModule(art, plan) {
    const fillPct = Math.round(plan.fillEfficiency * 100);
    if (plan.pagesVisible === 2 && art.pages >= 2) {
      const p1 = state.activePage;
      const p2 = (state.activePage + 1) % art.pages;
      return `
        <div class="mod-media" style="width:${plan.slotW}px; height:${plan.slotH}px; background:transparent; border:none;">
          <div class="media-spread">
            <div class="media-tile" onclick="nextPage()">
              ${generateArtSVG(art, p1, `P${p1 + 1}`)}
              <div class="media-badge-fill">填充 ${fillPct}% · 零黑边</div>
            </div>
            <div class="media-tile" onclick="nextPage()">
              ${generateArtSVG(art, p2, `P${p2 + 1}`)}
              <div class="media-badge-top">${p1 + 1}-${p2 + 1} / ${art.pages}</div>
              <button class="media-viewer-btn" onclick="event.stopPropagation(); showToast('打开沉浸大图查看器')">查看大图</button>
            </div>
          </div>
        </div>
      `;
    }
    return `
      <div class="mod-media" style="width:${plan.slotW}px; height:${plan.slotH}px; flex-shrink:0;">
        <div style="width:${plan.dispW}px; height:${plan.dispH}px; border-radius:14px; overflow:hidden; cursor:pointer;" onclick="nextPage()">
          ${generateArtSVG(art, state.activePage)}
        </div>
        <div class="media-badge-fill">填充 ${fillPct}%</div>
        ${art.pages > 1 ? `<div class="media-badge-top">${state.activePage + 1} / ${art.pages}</div>` : ''}
        ${art.pages > 1 ? `
          <div class="media-dots">
            ${Array.from({length: art.pages}).map((_, i) => `
              <button class="media-dot ${i === state.activePage ? 'active' : ''}" onclick="event.stopPropagation(); setPage(${i})"></button>
            `).join('')}
          </div>
        ` : ''}
        <button class="media-viewer-btn" onclick="event.stopPropagation(); showToast('打开沉浸大图查看器')">查看大图</button>
      </div>
    `;
  }

  function renderMetaModule(art, mode = 'vertical') {
    if (mode === 'compact-bar') {
      return `
        <div class="mod-card" style="padding:7px 9px; gap:6px; flex-shrink:0;">
          <div style="display:flex; align-items:center; justify-content:space-between; gap:8px;">
            <div style="display:flex; align-items:center; gap:7px; min-width:0;">
              <div class="avatar">狼</div>
              <div style="min-width:0;">
                <div class="work-title" style="font-size:14px;">${art.title} <span style="font-size:11px; color:var(--md-primary); font-weight:600;">· ${art.author}</span></div>
                <div style="font-size:10px; color:var(--md-on-surface-variant);">收藏 ${art.bookmarks} · ${art.pages}P · ${art.w}×${art.h}</div>
              </div>
            </div>
            <span class="metric-pill">#${art.id}</span>
          </div>
          <div class="action-row">
            <button class="btn-primary" onclick="showToast('开始下载原图 (${art.pages}P)')">⬇ 下载原图 (${art.pages}P)</button>
            <button class="btn-bookmark ${state.bookmarked ? 'checked' : ''}" onclick="toggleBookmark()">${state.bookmarked ? '♥ 已收藏' : '♡ 收藏'}</button>
            <button class="btn-icon-tonal ${state.watchLater ? 'active' : ''}" title="稍后再看" onclick="toggleWatchLater()">🔖</button>
            <button class="btn-icon-tonal" title="外部打开" onclick="showToast('外部程序打开')">↗</button>
          </div>
        </div>
      `;
    }
    // Vertical card (used beside portrait media in L-Split or right rail in Dual-Rail)
    return `
      <div class="mod-card" style="flex:1; justify-content:space-between; min-height:0;">
        <div style="display:flex; flex-direction:column; gap:6px;">
          <div class="work-title">${art.title}</div>
          <div class="author-row" onclick="showToast('查看画师：${art.author}')">
            <div class="avatar">狼</div>
            <div style="min-width:0; flex:1;">
              <div class="author-name">${art.author}</div>
              <div class="author-sub">全部作品与简介 ›</div>
            </div>
          </div>
          <div class="metrics-row">
            <span class="metric-pill primary">收藏 ${art.bookmarks}</span>
            <span class="metric-pill secondary">${art.pages}P</span>
            <span class="metric-pill">${art.w}×${art.h}</span>
          </div>
        </div>
        <div style="display:flex; flex-direction:column; gap:5px;">
          <button class="btn-primary" style="width:100%;" onclick="showToast('开始下载原图 (${art.pages}P)')">⬇ 下载原图 (${art.pages}P)</button>
          <div class="action-row">
            <button class="btn-bookmark ${state.bookmarked ? 'checked' : ''}" style="flex:1;" onclick="toggleBookmark()">${state.bookmarked ? '♥ 已收藏' : '♡ 收藏'}</button>
            <button class="btn-icon-tonal ${state.watchLater ? 'active' : ''}" title="稍后再看" onclick="toggleWatchLater()">🔖</button>
            <button class="btn-icon-tonal" title="外部打开" onclick="showToast('外部打开')">↗</button>
          </div>
        </div>
      </div>
    `;
  }

  function renderTagsModule(art, inCard = false) {
    const inner = `
      <div class="section-head">
        <span class="section-title"><span class="accent-bar"></span>作品标签</span>
        <span class="count-pill">${art.tags.length}</span>
      </div>
      <div class="tags-wrap">
        ${art.tags.map(t => `<button class="tag-chip ${state.selectedTag === t ? 'selected' : ''}" onclick="selectTag('${t}')"># ${t}</button>`).join('')}
      </div>
    `;
    return inCard ? `<div class="mod-card" style="padding:7px 9px;">${inner}</div>` : `<div style="flex-shrink:0;">${inner}</div>`;
  }

  function renderRelatedModule(bentoGrid = false) {
    if (bentoGrid) {
      return `
        <div class="mod-card" style="padding:7px 9px;">
          <div class="section-head" style="margin-bottom:4px;">
            <span class="section-title"><span class="accent-bar sec"></span>相关推荐</span>
            <span class="count-pill">${RELATED_WORKS.length}</span>
          </div>
          <div class="related-bento-grid">
            ${RELATED_WORKS.slice(0, 4).map(r => `
              <div class="related-bento-mini" style="background:linear-gradient(135deg, ${r.c1}, ${r.c2});" onclick="showToast('切换相关作品：${r.title}')">
                <span style="position:absolute; bottom:3px; left:5px; font-size:9.5px; font-weight:700; color:#fff; text-shadow:0 1px 3px rgba(0,0,0,0.8);">${r.title}</span>
              </div>
            `).join('')}
          </div>
        </div>
      `;
    }
    return `
      <div style="flex-shrink:0;">
        <div class="section-head">
          <span class="section-title"><span class="accent-bar sec"></span>相关作品推荐</span>
          <span class="count-pill">${RELATED_WORKS.length}</span>
        </div>
        <div class="related-strip">
          ${RELATED_WORKS.map(r => `
            <div class="related-card" onclick="showToast('切换相关作品：${r.title}')">
              <div class="related-thumb" style="background:linear-gradient(135deg, ${r.c1}, ${r.c2});">
                <span style="position:absolute; top:3px; right:3px; font-size:8.5px; font-weight:700; padding:1px 4px; border-radius:99px; background:rgba(17,20,13,0.72); color:#e3e5d8;">${r.badge}</span>
              </div>
              <div class="related-label">${r.title}</div>
            </div>
          `).join('')}
        </div>
      </div>
    `;
  }

  function renderCommentsModule() {
    return `
      <div class="mod-comments">
        <div class="section-head" style="margin-bottom:4px;">
          <span class="section-title"><span class="accent-bar ter"></span>评论（局部内滚）<span class="count-pill" style="margin-left:3px;">${COMMENTS.length}</span></span>
          <button class="expand-comments-btn" onclick="toggleFullComments(true)">⤢ 完整查看</button>
        </div>
        <div class="comments-scroll-list">
          ${COMMENTS.map(c => `
            <div class="comment-item">
              <div class="comment-avatar" style="background:${c.color};">${c.user.slice(0,1)}</div>
              <div style="min-width:0; flex:1;">
                <div class="comment-user">${c.user} <span style="font-weight:400; color:var(--md-on-surface-variant); margin-left:4px;">${c.time}</span></div>
                <div class="comment-text">${c.text}</div>
              </div>
            </div>
          `).join('')}
        </div>
        <form class="comment-input-row" onsubmit="postComment(event, 'inlineCommentInput')">
          <input class="comment-input" id="inlineCommentInput" type="text" placeholder="快速发评..." />
          <button class="comment-send" type="submit">发送</button>
        </form>
      </div>
    `;
  }

  function renderLowerInfoZone(art) {
    if (state.lowerStyle === 'bento') {
      return `
        <div style="display:grid; grid-template-columns:1fr 1.12fr; gap:7px; flex-shrink:0;">
          ${renderTagsModule(art, true)}
          ${renderRelatedModule(true)}
        </div>
        ${renderCommentsModule()}
      `;
    }
    return `
      ${renderTagsModule(art, false)}
      ${renderRelatedModule(false)}
      ${renderCommentsModule()}
    `;
  }

  // ================= MAIN RENDER =================
  function render() {
    const art = ARTWORKS[state.artKey];
    const pane = document.getElementById('inspectorPane');
    const frame = document.getElementById('desktopFrame');
    const body = document.getElementById('inspectorBody');

    pane.style.width = `${state.sidebarWidth}px`;
    frame.style.height = `${state.viewportHeight}px`;

    const { winner, candidates, innerW, innerH } = solveOptimalLayout(state.sidebarWidth, state.viewportHeight, art);
    const fillPct = Math.round(winner.fillEfficiency * 100);
    const wastePct = Math.max(0, 100 - fillPct);
    const areaPct = Math.round(winner.areaNorm * 100);

    // Update Telemetry HUD
    document.getElementById('solverHud').innerHTML = `
      <div class="hud-left">
        <div class="hud-title">
          <span>当前最优拓扑：${winner.name}</span>
          <span class="hud-pill good" style="font-size:10.5px;">${state.topologyLock ? '手动锁定' : '算法自动选中'}</span>
        </div>
        <div class="hud-desc">${winner.shortDesc} · 画作槽位 ${winner.slotW}×${winner.slotH}px，实际图像 ${winner.dispW}×${winner.dispH}px（拖动中间药丸线或侧栏边缘可实时重算）</div>
      </div>
      <div class="hud-metrics">
        <span class="hud-pill good">画幅填充率 ${fillPct}%（黑边 ${wastePct}%）</span>
        <span class="hud-pill teal">画作占屏面积 ${areaPct}%</span>
        <span class="hud-pill">外层滚动：0</span>
      </div>
    `;

    // Update Score Cards in left panel
    document.getElementById('autoModeBtn').classList.toggle('active', state.topologyLock === null);
    document.getElementById('scoreTable').innerHTML = candidates.map(c => `
      <div class="score-card ${c.id === winner.id ? 'winner' : ''}" style="${c.feasible ? '' : 'opacity:0.42;'}" onclick="${c.feasible ? `setTopologyLock('${c.id}')` : `showToast('当前宽高/画幅下该拓扑不可用')`}">
        <div class="score-card-head">
          <span>${c.name}</span>
          <span>${c.feasible ? c.score.toFixed(2) : 'N/A'}</span>
        </div>
        <div class="score-sub">${c.feasible ? `填充 ${Math.round(c.fillEfficiency*100)}% · 面积 ${Math.round(c.areaNorm*100)}%` : '未满足宽高/多图条件'}</div>
      </div>
    `).join('');

    // Render Selected Modular Topology inside Inspector
    if (winner.id === 'L_SPLIT_TOP') {
      body.innerHTML = `
        <div style="display:flex; flex-direction:column; height:100%; min-height:0;" id="splitRoot">
          <div style="display:flex; gap:8px; height:${winner.slotH}px; flex-shrink:0; align-items:stretch;">
            ${renderMediaModule(art, winner)}
            ${renderMetaModule(art, 'vertical')}
          </div>
          <div class="split-divider" id="splitDivider" title="上下拖拽微调画作高度，左侧画作宽度会按比例实时重算保持零黑边！">
            <span class="split-hint">⇅ 拖拽调比例（宽度实时贴合零黑边）</span>
            <div class="split-pill"></div>
            <span class="split-hint">${winner.slotH}px</span>
          </div>
          <div style="flex:1; min-height:0; display:flex; flex-direction:column; gap:7px; overflow:hidden;">
            ${renderLowerInfoZone(art)}
          </div>
        </div>
      `;
      bindSplitDrag(innerH);
    } else if (winner.id === 'MULTI_SPREAD_TOP' || winner.id === 'FULL_TOP_STACK') {
      body.innerHTML = `
        <div style="display:flex; flex-direction:column; height:100%; min-height:0;" id="splitRoot">
          <div style="flex-shrink:0; display:flex; justify-content:center;">
            ${renderMediaModule(art, winner)}
          </div>
          <div class="split-divider" id="splitDivider" title="上下拖拽微调画作与情报区比例">
            <span class="split-hint">⇅ 拖拽调比例</span>
            <div class="split-pill"></div>
            <span class="split-hint">${winner.slotH}px</span>
          </div>
          <div style="flex:1; min-height:0; display:flex; flex-direction:column; gap:7px; overflow:hidden;">
            ${renderMetaModule(art, 'compact-bar')}
            ${renderLowerInfoZone(art)}
          </div>
        </div>
      `;
      bindSplitDrag(innerH);
    } else if (winner.id === 'DUAL_RAIL') {
      body.innerHTML = `
        <div style="display:flex; gap:9px; height:100%; min-height:0;">
          <div style="width:${winner.slotW}px; flex-shrink:0; display:flex; flex-direction:column; gap:8px; min-height:0;">
            ${renderMediaModule(art, winner)}
            ${renderRelatedModule(false)}
          </div>
          <div style="flex:1; min-width:0; display:flex; flex-direction:column; gap:7px; min-height:0;">
            ${renderMetaModule(art, 'vertical')}
            ${renderTagsModule(art, true)}
            ${renderCommentsModule()}
          </div>
        </div>
      `;
    }

    // Update Full Comments Overlay Sheet content
    document.getElementById('sheetCount').textContent = COMMENTS.length;
    document.getElementById('sheetCommentsList').innerHTML = COMMENTS.map(c => `
      <div class="comment-item" style="padding:8px 10px;">
        <div class="comment-avatar" style="background:${c.color}; width:26px; height:26px; font-size:11px;">${c.user.slice(0,1)}</div>
        <div style="min-width:0; flex:1;">
          <div class="comment-user" style="font-size:12px;">${c.user} <span style="font-weight:400; color:var(--md-on-surface-variant); margin-left:6px; font-size:10.5px;">${c.time}</span></div>
          <div class="comment-text" style="font-size:12px; margin-top:2px;">${c.text}</div>
        </div>
      </div>
    `).join('');
    document.getElementById('commentsSheet').classList.toggle('open', state.fullCommentsOpen);
  }

  // ================= INTERACTIONS =================
  function setTopologyLock(id) {
    state.topologyLock = id;
    state.userTopHeightRatio = null;
    render();
  }
  function resetSplit() {
    state.userTopHeightRatio = null;
    showToast('已重置为算法默认黄金比例');
    render();
  }
  function nextPage() {
    const art = ARTWORKS[state.artKey];
    if (art.pages <= 1) return;
    state.activePage = (state.activePage + 1) % art.pages;
    render();
  }
  function setPage(i) { state.activePage = i; render(); }
  function toggleBookmark() { state.bookmarked = !state.bookmarked; showToast(state.bookmarked ? '已收藏' : '已取消收藏'); render(); }
  function toggleWatchLater() { state.watchLater = !state.watchLater; showToast(state.watchLater ? '已加入稍后再看' : '已移出稍后再看'); render(); }
  function selectTag(t) { state.selectedTag = state.selectedTag === t ? null : t; showToast(`标签直达搜索：#${t}`); render(); }
  function toggleFullComments(open) { state.fullCommentsOpen = open; render(); }

  function postComment(e, inputId) {
    e.preventDefault();
    const el = document.getElementById(inputId);
    const txt = el.value.trim();
    if (!txt) return;
    COMMENTS.unshift({ user: '我 (明澈)', time: '刚刚', color: '#d2ee93', text: txt });
    el.value = '';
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

  // Scheme C Draggable Split (with live Zero-Letterbox width recalculation!)
  function bindSplitDrag(innerH) {
    const divider = document.getElementById('splitDivider');
    const root = document.getElementById('splitRoot');
    if (!divider || !root) return;
    divider.onmousedown = (e) => {
      e.preventDefault();
      divider.classList.add('dragging');
      const rect = root.getBoundingClientRect();
      const onMove = (ev) => {
        const y = ev.clientY - rect.top;
        state.userTopHeightRatio = Math.max(0.22, Math.min(0.56, y / innerH));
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

  // Sidebar Edge Resize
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
        state.sidebarWidth = Math.round(Math.max(360, Math.min(680, startW + (startX - ev.clientX))));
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

  // Mock Background Feed
  (function renderMockFeed() {
    const items = [
      { title: '乘骑', c1: '#c9c2f5', c2: '#3f3666', selected: true },
      { title: '白面鸮 · 抚云间', c1: '#b6d27a', c2: '#2d3f1d' },
      { title: '雨夜霓虹', c1: '#68a6b8', c2: '#1b313a' },
      { title: '月下白狐', c1: '#d9a1b8', c2: '#462635' },
      { title: '晨雾山谷', c1: '#8db888', c2: '#233622' },
      { title: '机甲工坊', c1: '#bfa26b', c2: '#3a301c' }
    ];
    document.getElementById('mockMasonry').innerHTML = items.map(it => `
      <div class="mock-card ${it.selected ? 'selected' : ''}">
        <div class="mock-card-img" style="background:linear-gradient(145deg, ${it.c1}, ${it.c2});"></div>
        <div class="mock-card-meta">${it.title}</div>
      </div>
    `).join('');
  })();

  // Top Control Listeners
  document.querySelectorAll('#artworkSwitcher .seg-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#artworkSwitcher .seg-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.artKey = btn.dataset.art;
      state.activePage = 0;
      state.userTopHeightRatio = null;
      render();
    });
  });

  document.querySelectorAll('#lowerStyleSwitcher .seg-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#lowerStyleSwitcher .seg-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.lowerStyle = btn.dataset.lower;
      render();
    });
  });

  document.querySelectorAll('#multiModeSwitcher .seg-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('#multiModeSwitcher .seg-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      state.multiMode = btn.dataset.multi;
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

  render();
