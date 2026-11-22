(() => {
  const WORKS = {
    "portrait-multi": {
      id: "124890312",
      aspectClass: "aspect-portrait-multi",
      title: "部活後に顧問の先生とやって…",
      author: "area69",
      authorSub: "作者主页 · 142 作品",
      authorInitial: "A",
      pages: 3,
      resolution: "1480 × 2094",
      views: "48.2K",
      bookmarks: 6420,
      date: "2026-11-19",
      desc: "社团活动结束后的加练日常合集（共 3 页）。点击图片可进入完整阅读模式，左右滑动或点击底部指示点切换分镜。",
      tags: [
        { label: "R-18", r18: true },
        { label: "原创" },
        { label: "篮球部" },
        { label: "腹肌" },
        { label: "sweat" }
      ],
      palettes: [
        { bg1: "#2d3225", bg2: "#5e6a46", accent: "#e89c54", sub: "#b6d27a", label: "P1 · 体育馆夕阳分镜" },
        { bg1: "#2a2836", bg2: "#544c6e", accent: "#d992a8", sub: "#a0d0c7", label: "P2 · 更衣室特写差分" },
        { bg1: "#25312c", bg2: "#446356", accent: "#e2c179", sub: "#b6d27a", label: "P3 · 归途余韵" }
      ],
      comments: [
        { user: "kuro_88", time: "12 分钟前", text: "构图和光影质感太棒了，第 2 张的氛围拉满！", color: "#b6d27a" },
        { user: "mikan_sketch", time: "1 小时前", text: "球衣褶皱和汗水高光画得非常自然，收藏了。", color: "#a0d0c7" },
        { user: "sora_works", time: "3 小时前", text: "期待作者继续更新篮球部系列！", color: "#d7c994" }
      ]
    },
    "landscape": {
      id: "124912004",
      aspectClass: "aspect-landscape",
      title: "抚云间 · 苍穹观测台黄昏",
      author: "Ptilopsis_Lab",
      authorSub: "作者主页 · 68 作品",
      authorInitial: "P",
      pages: 1,
      resolution: "3840 × 2160",
      views: "92.6K",
      bookmarks: 14830,
      date: "2026-11-21",
      desc: "宽幅 16:9 场景插画：横图充分利用屏幕宽度，底部自然衔接标题、作者、标签与相关推荐，无需多余留白。",
      tags: [
        { label: "风景" },
        { label: "白面鸮" },
        { label: "黄昏" },
        { label: "厚涂" },
        { label: "壁纸" }
      ],
      palettes: [
        { bg1: "#1f2e2b", bg2: "#4f725b", accent: "#e6b87d", sub: "#b6d27a", label: "16:9 · 观测台全景" }
      ],
      comments: [
        { user: "zenith_v", time: "25 分钟前", text: "横屏在平板上左右分栏看简直像画册一样舒服。", color: "#a0d0c7" },
        { user: "lin_04", time: "2 小时前", text: "这个橄榄绿和落日金的配色太有抚云间那味了！", color: "#b6d27a" }
      ]
    },
    "long-comic": {
      id: "124930881",
      aspectClass: "aspect-long-comic",
      title: "【条漫】雨夜便利店的第四次偶遇 (1/6)",
      author: "yozora_comic",
      authorSub: "作者主页 · 54 作品",
      authorInitial: "Y",
      pages: 4,
      resolution: "900 × 4800",
      views: "61.4K",
      bookmarks: 8910,
      date: "2026-11-20",
      desc: "超长条漫在详情页按合理视口高度预览，避免无限拉长导致标签与相关推荐难以触达；点击「进入完整阅读模式」即可沉浸纵向连读。",
      tags: [
        { label: "漫画" },
        { label: "日常" },
        { label: "雨夜" },
        { label: "原创角色" },
        { label: "连载" }
      ],
      palettes: [
        { bg1: "#1e242c", bg2: "#3a4c5e", accent: "#9fd6c8", sub: "#b6d27a", label: "超长条漫 · 连续分镜预览" }
      ],
      comments: [
        { user: "rei_chan", time: "8 分钟前", text: "先预览前两格再点完整阅读，找标签和下一话方便多了！", color: "#b6d27a" },
        { user: "taka_m", time: "45 分钟前", text: "第四次偶遇的台词好戳人，快更下一话！", color: "#e0be86" }
      ]
    },
    "square": {
      id: "124951109",
      aspectClass: "aspect-square",
      title: "Botanical Study · 午后温室速写",
      author: "midori_atelier",
      authorSub: "作者主页 · 215 作品",
      authorInitial: "M",
      pages: 1,
      resolution: "2048 × 2048",
      views: "31.9K",
      bookmarks: 5120,
      date: "2026-11-22",
      desc: "1:1 方图作品在竖屏与横屏分栏下都能保持均衡的视觉重心，首屏完整露出主图、核心操作及全部标签。",
      tags: [
        { label: "植物" },
        { label: "色彩练习" },
        { label: "原创" },
        { label: "清爽" }
      ],
      palettes: [
        { bg1: "#25311e", bg2: "#5a7542", accent: "#d8ea9a", sub: "#a0d0c7", label: "1:1 · 温室光影构图" }
      ],
      comments: [
        { user: "hana_k", time: "19 分钟前", text: "叶脉的透光处理太通透了！", color: "#b6d27a" }
      ]
    }
  };

  const RELATED_WORKS = [
    { title: "夏合宿の午後", author: "area69", c1: "#3c4b2c", c2: "#8ca65f", accent: "#f0c27b" },
    { title: "放課後コート", author: "qtkat", c1: "#2b3b44", c2: "#567d8a", accent: "#b6d27a" },
    { title: "体育倉庫の影", author: "DAGASI", c1: "#45303a", c2: "#8c5b6e", accent: "#f2d0a4" },
    { title: "朝のストレッチ", author: "tmdj", c1: "#2f3d33", c2: "#5e8569", accent: "#d2ee93" },
    { title: "夕暮れの帰路", author: "れふぁんす", c1: "#423426", c2: "#916b43", accent: "#bcece3" },
    { title: "ベンチプレス", author: "area69", c1: "#2c3224", c2: "#6b7d4e", accent: "#e8a87c" }
  ];

  const state = {
    layout: "mobile", // mobile | tablet | legacy
    workKey: "portrait-multi",
    pageIndex: 0,
    bookmarked: false,
    followed: false,
    relatedExpanded: false,
    selectedTag: null,
    customComments: {}
  };

  const deviceShell = document.getElementById("deviceShell");
  const appViewport = document.getElementById("appViewport");
  const bannerTitle = document.getElementById("bannerTitle");
  const bannerDesc = document.getElementById("bannerDesc");
  const readerOverlay = document.getElementById("readerOverlay");
  const readerTitle = document.getElementById("readerTitle");
  const readerPageBadge = document.getElementById("readerPageBadge");
  const readerCanvas = document.getElementById("readerCanvas");
  const readerBottomBar = document.getElementById("readerBottomBar");
  const toastEl = document.getElementById("ptiloToast");

  let toastTimer = null;
  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toastEl.classList.remove("show"), 2000);
  }

  function buildArtSVG(work, pageIdx, compact = false) {
    const p = work.palettes[pageIdx % work.palettes.length];
    if (work.aspectClass === "aspect-long-comic" && !compact) {
      return `
        <svg viewBox="0 0 360 760" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="${work.title}">
          <defs>
            <linearGradient id="cg1" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0%" stop-color="${p.bg1}"/><stop offset="100%" stop-color="${p.bg2}"/>
            </linearGradient>
          </defs>
          <rect width="360" height="760" fill="#121619"/>
          <!-- Panel 1 -->
          <rect x="14" y="42" width="332" height="190" rx="14" fill="url(#cg1)"/>
          <circle cx="275" cy="95" r="34" fill="${p.accent}" opacity="0.32"/>
          <path d="M14 196 Q130 156 346 184 L346 232 L14 232 Z" fill="#0f1419" opacity="0.65"/>
          <rect x="30" y="60" width="128" height="34" rx="17" fill="#f3f5ec" opacity="0.92"/>
          <text x="46" y="81" fill="#182012" font-size="12" font-weight="700">又下雨了啊……</text>
          <!-- Panel 2 -->
          <rect x="14" y="246" width="160" height="180" rx="14" fill="#22303c"/>
          <rect x="186" y="246" width="160" height="180" rx="14" fill="#2c3a32"/>
          <circle cx="94" cy="322" r="42" fill="${p.sub}" opacity="0.35"/>
          <rect x="210" y="270" width="112" height="130" rx="12" fill="${p.accent}" opacity="0.22"/>
          <text x="34" y="408" fill="#dbe3d6" font-size="11" font-weight="600">便利店门口的暖光</text>
          <text x="208" y="408" fill="#dbe3d6" font-size="11" font-weight="600">「要一起撑伞吗？」</text>
          <!-- Panel 3 -->
          <rect x="14" y="440" width="332" height="180" rx="14" fill="url(#cg1)"/>
          <path d="M14 570 Q180 510 346 565 L346 620 L14 620 Z" fill="#0e1214" opacity="0.72"/>
          <text x="180" y="532" text-anchor="middle" fill="#eef3e4" font-size="14" font-weight="700">第 3 格 · 完整阅读模式可继续向下滚动</text>
          <!-- Panel 4 -->
          <rect x="14" y="634" width="332" height="110" rx="14" fill="#1d2824"/>
          <text x="180" y="694" text-anchor="middle" fill="${p.sub}" font-size="13" font-weight="700">To be continued · 4/4</text>
        </svg>
      `;
    }

    const isWide = work.aspectClass === "aspect-landscape";
    const isSq = work.aspectClass === "aspect-square";
    const vb = isWide ? "0 0 640 360" : isSq ? "0 0 420 420" : "0 0 360 480";
    const w = isWide ? 640 : isSq ? 420 : 360;
    const h = isWide ? 360 : isSq ? 420 : 480;

    return `
      <svg viewBox="${vb}" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="${work.title}">
        <defs>
          <linearGradient id="g-${work.id}-${pageIdx}" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stop-color="${p.bg1}"/>
            <stop offset="100%" stop-color="${p.bg2}"/>
          </linearGradient>
        </defs>
        <rect width="${w}" height="${h}" fill="url(#g-${work.id}-${pageIdx})"/>
        <circle cx="${w * 0.72}" cy="${h * 0.28}" r="${Math.min(w, h) * 0.22}" fill="${p.accent}" opacity="0.28"/>
        <circle cx="${w * 0.28}" cy="${h * 0.64}" r="${Math.min(w, h) * 0.28}" fill="${p.sub}" opacity="0.16"/>
        <path d="M0 ${h * 0.76} Q${w * 0.36} ${h * 0.56} ${w} ${h * 0.72} L${w} ${h} L0 ${h} Z" fill="#0d110a" opacity="0.45"/>
        <line x1="${w * 0.52}" y1="${h * 0.08}" x2="${w * 0.42}" y2="${h * 0.92}" stroke="#f4f6ec" stroke-opacity="0.22" stroke-width="2.5"/>
        <rect x="${w * 0.08}" y="${h * 0.14}" width="${w * 0.36}" height="${h * 0.12}" rx="12" fill="#f4f6ec" opacity="0.14"/>
        <text x="${w * 0.5}" y="${h * 0.5}" text-anchor="middle" fill="#f4f6ec" font-size="${isWide ? 22 : 16}" font-weight="800" opacity="0.92">${p.label}</text>
        <text x="${w * 0.5}" y="${h * 0.5 + 26}" text-anchor="middle" fill="${p.sub}" font-size="12" font-weight="600" opacity="0.88">${work.resolution} · 点击全屏查看</text>
      </svg>
    `;
  }

  function buildThumbSVG(item, idx) {
    return `
      <svg viewBox="0 0 120 150" xmlns="http://www.w3.org/2000/svg">
        <defs>
          <linearGradient id="rt-${idx}" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stop-color="${item.c1}"/><stop offset="100%" stop-color="${item.c2}"/>
          </linearGradient>
        </defs>
        <rect width="120" height="150" fill="url(#rt-${idx})"/>
        <circle cx="84" cy="44" r="24" fill="${item.accent}" opacity="0.34"/>
        <path d="M0 112 Q54 88 120 108 L120 150 L0 150 Z" fill="#0e110b" opacity="0.45"/>
        <text x="10" y="136" fill="#eef2e4" font-size="10" font-weight="700">${item.author}</text>
      </svg>
    `;
  }

  function updateBanner() {
    const map = {
      mobile: [
        "完整沉浸式详情页 · 手机竖屏",
        "放弃 Bottom Sheet 弹窗，顶部导航覆盖在图片上方并随滚动平滑收缩；竖图限制最大高度，首屏即可同时浏览图片、标题/作者、高频操作与标签。"
      ],
      tablet: [
        "完整沉浸式详情页 · 平板 / 横屏响应式双栏",
        "左侧固定展示完整作品画布与多图切换，右侧独立滚动呈现作者、操作栏、标签、相关推荐与评论，不浪费横向空间也不隐藏任何信息。"
      ],
      legacy: [
        "对比视图 · 旧版 Bottom Sheet 弹窗",
        "顶部背景导航与弹窗把手挤占约 160px 垂直空间，首屏仅剩半截推荐条与折叠的评论入口，需要额外点击展开。"
      ]
    };
    bannerTitle.textContent = map[state.layout][0];
    bannerDesc.textContent = map[state.layout][1];
  }

  function renderMediaHero(work) {
    const isMulti = work.pages > 1 && work.aspectClass !== "aspect-long-comic";
    const dotsHtml = isMulti
      ? `<div class="carousel-dots-pill" aria-label="切换多图">
          ${Array.from({ length: work.pages }, (_, i) => `
            <button class="dot-btn ${i === state.pageIndex ? "active" : ""}" data-page="${i}" type="button" aria-label="第 ${i + 1} 页"></button>
          `).join("")}
        </div>`
      : "";

    const peekHtml = isMulti && state.layout !== "legacy"
      ? `<div class="peek-slide" data-next-page="1" title="切换下一页">
          ${buildArtSVG(work, state.pageIndex + 1, true)}
        </div>`
      : "";

    const comicOverlay = work.aspectClass === "aspect-long-comic"
      ? `<div class="comic-fade-cta">
          <button class="comic-read-btn" data-open-reader="1" type="button">进入完整阅读模式 (${work.pages} 格)</button>
        </div>`
      : `<button class="page-counter-pill" data-open-reader="1" type="button">
          ${isMulti ? `${state.pageIndex + 1} / ${work.pages} · 完整查看` : "完整查看"}
        </button>`;

    return `
      <div class="media-hero ${work.aspectClass}">
        <div class="carousel-track">
          <div class="artwork-canvas" data-open-reader="1">
            ${buildArtSVG(work, state.pageIndex)}
          </div>
          ${peekHtml}
        </div>
        ${dotsHtml}
        ${comicOverlay}
      </div>
    `;
  }

  function renderDetailFlow(work) {
    const comments = [...(state.customComments[work.id] || []), ...work.comments];
    const totalBookmarks = work.bookmarks + (state.bookmarked ? 1 : 0);

    return `
      <div class="detail-flow">
        <!-- TIER 1: HIGH PRIORITY -->
        <section class="tier-block hero-meta-block" data-tier="1">
          <span class="tier-tag">高优先级</span>
          <h1 class="artwork-title">${work.title}</h1>
          <div class="author-action-bar">
            <div class="author-pill" data-author-jump="1">
              <div class="author-avatar">${work.authorInitial}</div>
              <div class="author-info">
                <div class="author-name">${work.author}</div>
                <div class="author-sub">${work.authorSub}</div>
              </div>
              <button class="follow-mini ${state.followed ? "followed" : ""}" data-follow="1" type="button">
                ${state.followed ? "已关注" : "+ 关注"}
              </button>
            </div>
            <div class="action-cluster">
              <button class="act-btn primary-tonal" data-download="1" type="button" title="下载原图" aria-label="下载原图">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M12 3v12m0 0l-4.5-4.5M12 15l4.5-4.5M4 20h16"/>
                </svg>
              </button>
              <button class="act-btn ${state.bookmarked ? "bookmarked" : ""}" data-bookmark="1" type="button" title="收藏作品" aria-label="收藏作品">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="${state.bookmarked ? "currentColor" : "none"}" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M19.5 12.6L12 20l-7.5-7.4A5 5 0 0 1 12 5.9a5 5 0 0 1 7.5 6.7z"/>
                </svg>
              </button>
              <button class="act-btn" data-share="1" type="button" title="外部打开 / 分享" aria-label="外部打开或分享">
                <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M14 4h6v6M10 14L20 4M19 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h5"/>
                </svg>
              </button>
            </div>
          </div>
          <div class="conjoined-jump ${state.bookmarked ? "visible" : ""}">
            <span>已收藏该作品 · 顺便逛逛 ${work.author} 的主页？</span>
            <button type="button" data-author-jump="1">前往作者页 →</button>
          </div>
        </section>

        <!-- TIER 2A: TAGS -->
        <section class="tier-block" data-tier="2">
          <span class="tier-tag">中优先级</span>
          <div class="section-header">
            <div class="section-title"><span class="accent-pill"></span>作品标签</div>
            <span class="count-badge">${work.tags.length}</span>
          </div>
          <div class="tags-flow">
            ${work.tags.map(t => `
              <button class="tag-chip ${t.r18 ? "r18" : ""} ${state.selectedTag === t.label ? "active" : ""}" data-tag="${t.label}" type="button">
                <span class="hash">#</span>${t.label}
              </button>
            `).join("")}
          </div>
        </section>

        <!-- TIER 2B: RELATED WORKS -->
        <section class="tier-block" data-tier="2">
          <span class="tier-tag">中优先级</span>
          <div class="section-header">
            <div class="section-title"><span class="accent-pill sec"></span>相关作品推荐</div>
            <div class="section-meta">
              <span class="count-badge">${RELATED_WORKS.length}</span>
              <button class="link-btn" data-toggle-related="1" type="button">
                ${state.relatedExpanded ? "收起横滑" : "查看全部 →"}
              </button>
            </div>
          </div>
          <div class="related-rail ${state.relatedExpanded ? "expanded" : ""}">
            ${RELATED_WORKS.map((item, idx) => `
              <article class="related-item" data-related-title="${item.title}">
                <div class="related-thumb">${buildThumbSVG(item, idx)}</div>
                <div class="related-caption">${item.title}</div>
              </article>
            `).join("")}
          </div>
        </section>

        <!-- TIER 3A: COMMENTS IN NATURAL FLOW -->
        <section class="tier-block comments-section" data-tier="3">
          <span class="tier-tag">低优先级</span>
          <div class="section-header" style="margin-bottom:0">
            <div class="section-title"><span class="accent-pill ter"></span>评论</div>
            <span class="count-badge">${comments.length} 条</span>
          </div>
          <div class="comment-list">
            ${comments.map(c => `
              <div class="comment-row">
                <div class="comment-ava" style="background:${c.color}">${c.user[0].toUpperCase()}</div>
                <div class="comment-body">
                  <div class="comment-head">
                    <span class="comment-user">${c.user}</span>
                    <span class="comment-time">${c.time}</span>
                  </div>
                  <div class="comment-text">${c.text}</div>
                </div>
              </div>
            `).join("")}
          </div>
          <form class="comment-composer" id="commentForm">
            <input class="comment-input" id="commentInput" type="text" placeholder="写下你的评论…" maxlength="120" />
            <button class="comment-send" type="submit">发送</button>
          </form>
        </section>

        <!-- TIER 3B: STATS & METADATA -->
        <section class="tier-block" data-tier="3">
          <span class="tier-tag">低优先级</span>
          <div class="section-header">
            <div class="section-title"><span class="accent-pill ter"></span>作品信息与统计</div>
            <span class="count-badge">ID ${work.id}</span>
          </div>
          <div class="meta-grid">
            <div class="stat-tile"><div class="stat-label">浏览</div><div class="stat-val">${work.views}</div></div>
            <div class="stat-tile"><div class="stat-label">收藏</div><div class="stat-val">${totalBookmarks.toLocaleString()}</div></div>
            <div class="stat-tile"><div class="stat-label">发布日期</div><div class="stat-val">${work.date}</div></div>
          </div>
          <div class="artwork-desc" style="margin-top:8px">${work.desc}</div>
        </section>
      </div>
    `;
  }

  function render() {
    const work = WORKS[state.workKey];
    deviceShell.className = `device-shell layout-${state.layout}`;
    updateBanner();

    if (state.layout === "tablet") {
      appViewport.innerHTML = `
        <div class="tablet-split">
          <div class="tablet-media-pane">
            <div class="immersive-topbar">
              <button class="icon-fab" data-back="1" type="button" aria-label="返回">←</button>
              <div class="topbar-actions">
                <button class="icon-fab" data-open-reader="1" type="button" title="全屏查看" aria-label="全屏查看">⛶</button>
                <button class="icon-fab" data-more="1" type="button" aria-label="更多">⋯</button>
              </div>
            </div>
            ${renderMediaHero(work)}
          </div>
          <div class="tablet-info-pane">
            ${renderDetailFlow(work)}
          </div>
        </div>
      `;
    } else if (state.layout === "legacy") {
      appViewport.innerHTML = `
        <div class="legacy-sheet-chrome">
          <div class="sheet-handle"></div>
          <div class="sheet-header-row">
            <div class="sheet-title-wrap">
              <span class="scallop-icon">▤</span>
              <span>作品详情</span>
            </div>
            <button class="icon-fab" style="width:32px;height:32px;background:var(--md-surface-container-high);color:var(--md-on-surface)" data-back="1" type="button">✕</button>
          </div>
        </div>
        <div class="mobile-scroll-page" id="scrollPage">
          ${renderMediaHero(work)}
          ${renderDetailFlow(work)}
        </div>
      `;
    } else {
      appViewport.innerHTML = `
        <div class="mobile-scroll-page" id="scrollPage">
          <div class="immersive-topbar" id="immersiveTopbar">
            <button class="icon-fab" data-back="1" type="button" aria-label="返回">←</button>
            <div class="topbar-compact-meta">
              <div class="topbar-compact-title">${work.title}</div>
              <div class="topbar-compact-author">${work.author}</div>
            </div>
            <div class="topbar-actions">
              <button class="icon-fab" data-bookmark="1" type="button" aria-label="快捷收藏">${state.bookmarked ? "♥" : "♡"}</button>
              <button class="icon-fab" data-more="1" type="button" aria-label="更多">⋯</button>
            </div>
          </div>
          ${renderMediaHero(work)}
          ${renderDetailFlow(work)}
        </div>
      `;
    }

    bindViewportEvents(work);
  }

  function openReader(work) {
    readerTitle.textContent = work.title;
    readerPageBadge.textContent = work.aspectClass === "aspect-long-comic"
      ? `条漫连读 · ${work.pages} 格`
      : `${state.pageIndex + 1} / ${work.pages}`;
    readerCanvas.className = `reader-canvas ${work.aspectClass === "aspect-long-comic" ? "comic-vertical" : ""}`;
    readerCanvas.innerHTML = buildArtSVG(work, state.pageIndex, false);
    readerBottomBar.innerHTML = work.pages > 1 && work.aspectClass !== "aspect-long-comic"
      ? Array.from({ length: work.pages }, (_, i) => `
          <button class="seg-btn ${i === state.pageIndex ? "active" : ""}" data-reader-page="${i}" type="button">第 ${i + 1} 页</button>
        `).join("")
      : `<span style="font-size:12px;color:#c4c8b6">双指缩放 / 滚轮浏览 · ${work.resolution}</span>`;
    readerOverlay.hidden = false;

    readerBottomBar.querySelectorAll("[data-reader-page]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.pageIndex = Number(btn.dataset.readerPage);
        openReader(work);
        render();
      });
    });
  }

  function bindViewportEvents(work) {
    const scrollPage = document.getElementById("scrollPage");
    const topbar = document.getElementById("immersiveTopbar");
    if (scrollPage && topbar) {
      scrollPage.addEventListener("scroll", () => {
        topbar.classList.toggle("scrolled", scrollPage.scrollTop > 180);
      }, { passive: true });
    }

    appViewport.querySelectorAll("[data-page]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.pageIndex = Number(btn.dataset.page);
        render();
      });
    });

    appViewport.querySelectorAll("[data-next-page]").forEach(el => {
      el.addEventListener("click", () => {
        state.pageIndex = (state.pageIndex + 1) % work.pages;
        render();
      });
    });

    appViewport.querySelectorAll("[data-open-reader]").forEach(el => {
      el.addEventListener("click", () => openReader(work));
    });

    appViewport.querySelectorAll("[data-bookmark]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.bookmarked = !state.bookmarked;
        showToast(state.bookmarked ? "已收藏 · 可直接跳转作者主页" : "已取消收藏");
        render();
      });
    });

    appViewport.querySelectorAll("[data-follow]").forEach(btn => {
      btn.addEventListener("click", (e) => {
        e.stopPropagation();
        state.followed = !state.followed;
        showToast(state.followed ? `已关注画师 ${work.author}` : `已取消关注 ${work.author}`);
        render();
      });
    });

    appViewport.querySelectorAll("[data-author-jump]").forEach(el => {
      el.addEventListener("click", () => showToast(`进入画师空间：${work.author}`));
    });

    appViewport.querySelectorAll("[data-download]").forEach(btn => {
      btn.addEventListener("click", () => showToast(`开始下载原图 (${work.resolution})`));
    });

    appViewport.querySelectorAll("[data-share]").forEach(btn => {
      btn.addEventListener("click", () => showToast(`已在外部浏览器打开 ID ${work.id}`));
    });

    appViewport.querySelectorAll("[data-back]").forEach(btn => {
      btn.addEventListener("click", () => showToast("返回发现流（保留浏览位置）"));
    });

    appViewport.querySelectorAll("[data-more]").forEach(btn => {
      btn.addEventListener("click", () => showToast("更多：复制链接 / 屏蔽标签 / 查看原图信息"));
    });

    appViewport.querySelectorAll("[data-tag]").forEach(btn => {
      btn.addEventListener("click", () => {
        const tag = btn.dataset.tag;
        state.selectedTag = state.selectedTag === tag ? null : tag;
        showToast(state.selectedTag ? `搜索标签：#${tag}` : "取消标签选中");
        render();
      });
    });

    appViewport.querySelectorAll("[data-toggle-related]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.relatedExpanded = !state.relatedExpanded;
        render();
      });
    });

    appViewport.querySelectorAll("[data-related-title]").forEach(card => {
      card.addEventListener("click", () => showToast(`切换到相关作品：${card.dataset.relatedTitle}`));
    });

    const form = document.getElementById("commentForm");
    if (form) {
      form.addEventListener("submit", (e) => {
        e.preventDefault();
        const input = document.getElementById("commentInput");
        const text = input.value.trim();
        if (!text) return;
        state.customComments[work.id] = [
          { user: "HibernalGlow", time: "刚刚", text, color: "#b6d27a" },
          ...(state.customComments[work.id] || [])
        ];
        showToast("评论已发送");
        render();
      });
    }
  }

  // Control Deck bindings
  document.querySelectorAll("[data-layout]").forEach(btn => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-layout]").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      state.layout = btn.dataset.layout;
      render();
    });
  });

  document.querySelectorAll("[data-work]").forEach(btn => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-work]").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      state.workKey = btn.dataset.work;
      state.pageIndex = 0;
      state.selectedTag = null;
      render();
    });
  });

  const toggleDensityBtn = document.getElementById("toggleDensityBtn");
  toggleDensityBtn.addEventListener("click", () => {
    const active = document.body.classList.toggle("show-density");
    toggleDensityBtn.setAttribute("aria-pressed", String(active));
  });

  const toggleThemeBtn = document.getElementById("toggleThemeBtn");
  toggleThemeBtn.addEventListener("click", () => {
    const isLight = document.body.classList.toggle("theme-light");
    toggleThemeBtn.setAttribute("aria-pressed", String(isLight));
    toggleThemeBtn.textContent = isLight ? "深色主题" : "浅色主题";
  });

  document.getElementById("closeReaderBtn").addEventListener("click", () => {
    readerOverlay.hidden = true;
  });

  render();
})();
