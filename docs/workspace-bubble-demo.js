// ==================== Procedural SVG Art & Avatars ====================
const ARTISTS = [
  { id: 'art-mochizuki', name: '望月けい', handle: '@key_999', hue: 342, accent: '#FF6B9D', bg: '#2B1626', works: [
    { id: '12345', title: '苍穹回响 · Reverb', pages: 3, tags: ['原创', '色彩构成', '厚涂'] },
    { id: '12389', title: '霓虹残影 #04', pages: 2, tags: ['赛博', '角色设计'] },
    { id: '12410', title: '白昼梦游者', pages: 1, tags: ['插画', '光影'] },
    { id: '12455', title: '星屑信号塔', pages: 4, tags: ['概念图', '高饱和'] }
  ]},
  { id: 'art-mika', name: 'Mika Pikazo', handle: '@MikaPikaZo', hue: 205, accent: '#38BDF8', bg: '#132238', works: [
    { id: '3831005', title: '原色狂想曲', pages: 3, tags: ['POP', '霓虹', '封面'] },
    { id: '3831042', title: '星尘舞步 Ver.2', pages: 2, tags: ['人设', '动态'] },
    { id: '3831099', title: '极光涂鸦集', pages: 5, tags: ['画集', '多图'] }
  ]},
  { id: 'art-yoneyama', name: '米山舞', handle: '@yoneyamai', hue: 268, accent: '#C084FC', bg: '#1F1630', works: [
    { id: '55102', title: '逆光之翼 · SSS', pages: 2, tags: ['光影', '动画感', '仰角'] },
    { id: '55148', title: '硝烟与花瓣', pages: 3, tags: ['氛围', '角色'] },
    { id: '55201', title: '零重力瞬间', pages: 1, tags: ['构图', '冷暖对比'] }
  ]},
  { id: 'art-ask', name: 'ASK', handle: '@askziye', hue: 12, accent: '#FB7185', bg: '#2A1818', works: [
    { id: '88210', title: '绯红茶会', pages: 3, tags: ['古典', '红黑', '精致'] },
    { id: '88244', title: '白鸽与钟楼', pages: 2, tags: ['明日方舟', '叙事'] },
    { id: '88290', title: '静谧午后', pages: 1, tags: ['质感', '光晕'] }
  ]},
  { id: 'art-lm7', name: 'LM7', handle: '@__LM7__', hue: 162, accent: '#34D399', bg: '#112621', works: [
    { id: '90112', title: '迷雾驿站', pages: 2, tags: ['世界观', '奇幻'] },
    { id: '90155', title: '旧城守望者', pages: 3, tags: ['厚涂', '细节'] }
  ]},
  { id: 'art-liduke', name: 'Liduke', handle: '@lidukelaya', hue: 36, accent: '#FBBF24', bg: '#282012', works: [
    { id: '95401', title: '黄昏誓约', pages: 2, tags: ['角色', '礼服'] },
    { id: '95432', title: '抚云间草稿', pages: 3, tags: ['设定', '涂鸦'] }
  ]}
];

const PRES_LABELS = {
  sidebar: '侧栏固定',
  floating: '居中悬浮',
  split: '1:1 分屏',
  dome: '穹顶展开'
};

function makeAvatarSVG(artist, idxBadge = '') {
  const initials = artist.name.slice(0, 2);
  return `<svg viewBox="0 0 80 80" xmlns="http://www.w3.org/2000/svg">
    <defs><linearGradient id="av-${artist.id}" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="${artist.accent}"/>
      <stop offset="100%" stop-color="${artist.bg}"/>
    </linearGradient></defs>
    <rect width="80" height="80" fill="url(#av-${artist.id})"/>
    <circle cx="58" cy="22" r="22" fill="#fff" opacity="0.16"/>
    <circle cx="20" cy="64" r="18" fill="${artist.accent}" opacity="0.35"/>
    <text x="40" y="47" text-anchor="middle" fill="#fff" font-size="24" font-weight="800" font-family="system-ui">${initials}</text>
    ${idxBadge ? `<rect x="46" y="4" width="30" height="18" rx="9" fill="#1A1C16" opacity="0.82"/><text x="61" y="16" text-anchor="middle" fill="#fff" font-size="10" font-weight="700">${idxBadge}</text>` : ''}
  </svg>`;
}

function makeArtSVG(artist, work, pageIdx = 0) {
  const h1 = (artist.hue + pageIdx * 28) % 360;
  const h2 = (artist.hue + 55 + pageIdx * 20) % 360;
  const uid = `g-${work.id}-${pageIdx}`;
  return `<svg viewBox="0 0 320 200" xmlns="http://www.w3.org/2000/svg">
    <defs><linearGradient id="${uid}" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="hsl(${h1}, 62%, 44%)"/>
      <stop offset="100%" stop-color="hsl(${h2}, 48%, 18%)"/>
    </linearGradient></defs>
    <rect width="320" height="200" fill="url(#${uid})"/>
    <circle cx="${70 + pageIdx * 35}" cy="65" r="56" fill="hsl(${h2}, 85%, 72%)" opacity="0.26"/>
    <path d="M0 155 Q110 ${105 + pageIdx * 12} 210 140 T320 120 L320 200 L0 200 Z" fill="#000" opacity="0.24"/>
    <rect x="16" y="16" width="66" height="22" rx="11" fill="#000" opacity="0.36"/>
    <text x="49" y="31" text-anchor="middle" fill="#fff" font-size="11" font-weight="700">P${pageIdx + 1} / ${work.pages}</text>
    <text x="18" y="176" fill="#fff" font-size="14" font-weight="800" opacity="0.92">${work.title}</text>
  </svg>`;
}

// ==================== WorkspaceManager State ====================
const MAX_VISIBLE_EXPANDED = 5;
const MAX_VISIBLE_COLLAPSED = 2;
const LRU_ACTIVE_LIMIT = 4; // Workspaces beyond 4 most-recently-used enter LRU dormant state

let wsSeq = 1;
const state = {
  device: 'tablet',          // 'tablet' | 'phone'
  viewMode: 'workspace',     // 'workspace' | 'feed'
  barState: 'collapsed',     // 'stashed' | 'collapsed' | 'expanded'
  selectedWorkspaceId: 'ws-1',
  overflowOpen: false,
  phonePos: { side: 'right', y: 540 },
  logs: [],
  workspaces: [
    createWorkspaceObj(ARTISTS[0], 'sidebar', ['12345', '12389'], '12345'),
    createWorkspaceObj(ARTISTS[1], 'floating', ['3831005', '3831042'], '3831005'),
    createWorkspaceObj(ARTISTS[2], 'split', ['55102'], '55102'),
    createWorkspaceObj(ARTISTS[3], 'dome', ['88210'], '88210')
  ]
};

function createWorkspaceObj(artist, presentation = 'sidebar', tabIds = null, activeTabId = null) {
  const id = `ws-${wsSeq++}`;
  const tabs = (tabIds || [artist.works[0].id]).map(wid => {
    const w = artist.works.find(x => x.id === wid) || artist.works[0];
    return { workId: w.id, pageIdx: 0 };
  });
  return {
    workspaceId: id,
    artistId: artist.id,
    presentationState: presentation, // 'sidebar' | 'floating' | 'split' | 'dome'
    artworkTabs: tabs,
    activeWorkId: activeTabId || (tabs[0] ? tabs[0].workId : null),
    scrollTop: 0,
    lastUsedAt: Date.now() + wsSeq,
    dormant: false
  };
}

function getArtist(artistId) { return ARTISTS.find(a => a.id === artistId); }
function getActiveWs() { return state.workspaces.find(w => w.workspaceId === state.selectedWorkspaceId) || null; }

function updateLruDormancy() {
  const sorted = [...state.workspaces].sort((a, b) => b.lastUsedAt - a.lastUsedAt);
  sorted.forEach((ws, idx) => { ws.dormant = idx >= LRU_ACTIVE_LIMIT; });
}

function logEvent(msg) {
  const t = new Date().toLocaleTimeString('zh-CN', { hour12: false, minute: '2-digit', second: '2-digit' });
  state.logs.unshift(`[${t}] ${msg}`);
  if (state.logs.length > 24) state.logs.pop();
}

let toastTimer;
function showToast(msg) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 2100);
}

// ==================== Actions ====================
function selectWorkspace(wsId, collapseAfter = false) {
  const ws = state.workspaces.find(w => w.workspaceId === wsId);
  if (!ws) return;
  const wasDormant = ws.dormant;
  state.selectedWorkspaceId = wsId;
  state.viewMode = 'workspace';
  ws.lastUsedAt = Date.now();
  state.overflowOpen = false;
  if (collapseAfter) state.barState = 'collapsed';
  updateLruDormancy();
  const artist = getArtist(ws.artistId);
  logEvent(`切换至 ${ws.workspaceId} (${artist.name}) · 恢复 ${PRES_LABELS[ws.presentationState]}${wasDormant ? ' [LRU唤醒]' : ''}`);
  if (wasDormant) showToast(`已从 LRU 休眠恢复：${artist.name} (${ws.workspaceId})`);
  render();
}

function dismissWorkspace(wsId) {
  const idx = state.workspaces.findIndex(w => w.workspaceId === wsId);
  if (idx === -1) return;
  const ws = state.workspaces[idx];
  const artist = getArtist(ws.artistId);
  state.workspaces.splice(idx, 1);
  logEvent(`关闭工作区 ${ws.workspaceId} (${artist.name}) — 销毁实例`);
  showToast(`已关闭工作区：${artist.name} (${ws.workspaceId})`);
  if (state.selectedWorkspaceId === wsId) {
    state.selectedWorkspaceId = state.workspaces[0]?.workspaceId || null;
    if (!state.selectedWorkspaceId) state.viewMode = 'feed';
  }
  updateLruDormancy();
  render();
}

function openArtistWorkspace(artistId, forceNew = false) {
  const artist = getArtist(artistId);
  if (!artist) return;
  if (!forceNew) {
    const existing = state.workspaces.find(w => w.artistId === artistId);
    if (existing) {
      selectWorkspace(existing.workspaceId, true);
      showToast(`已切回现有工作区 ${existing.workspaceId}`);
      return;
    }
  }
  const modes = ['sidebar', 'floating', 'split', 'dome'];
  const pres = modes[state.workspaces.length % modes.length];
  const ws = createWorkspaceObj(artist, pres);
  state.workspaces.unshift(ws);
  state.selectedWorkspaceId = ws.workspaceId;
  state.viewMode = 'workspace';
  updateLruDormancy();
  logEvent(`新建工作区 ${ws.workspaceId} (${artist.name}) · 默认 ${PRES_LABELS[pres]}`);
  showToast(`已创建独立工作区 ${ws.workspaceId}：${artist.name}`);
  render();
}

function setBarState(next) {
  state.barState = next;
  if (next !== 'expanded') state.overflowOpen = false;
  logEvent(`BubbleBar -> ${next.toUpperCase()}（工作区均保留）`);
  render();
}

function openArtworkInActiveWs(workId) {
  const ws = getActiveWs();
  if (!ws) return;
  let tab = ws.artworkTabs.find(t => t.workId === workId);
  if (!tab) {
    tab = { workId, pageIdx: 0 };
    ws.artworkTabs.push(tab);
  }
  ws.activeWorkId = workId;
  logEvent(`${ws.workspaceId} 打开作品 #${workId}`);
  render();
}

function closeArtworkTab(workId) {
  const ws = getActiveWs();
  if (!ws) return;
  ws.artworkTabs = ws.artworkTabs.filter(t => t.workId !== workId);
  if (ws.activeWorkId === workId) {
    ws.activeWorkId = ws.artworkTabs[0]?.workId || null;
  }
  logEvent(`${ws.workspaceId} 关闭作品标签 #${workId}`);
  render();
}

// ==================== Rendering ====================
function render() {
  const frame = document.getElementById('deviceFrame');
  frame.className = `device ${state.device}`;

  // Sync top workbench buttons
  document.querySelectorAll('#deviceSeg .seg-btn').forEach(b => b.classList.toggle('active', b.dataset.device === state.device));
  document.querySelectorAll('#barStateSeg .seg-btn').forEach(b => b.classList.toggle('active', b.dataset.bstate === state.barState));

  // Hint strip
  const hintStrip = document.getElementById('hintStrip');
  hintStrip.innerHTML = state.device === 'phone'
    ? `<span class="hint-chip">👆 单击气泡展开 / 收起</span>
       <span class="hint-chip">✋ 长按气泡呼出 Halo 环形快切</span>
       <span class="hint-chip">🧲 拖动气泡可吸附左右边缘</span>
       <span class="hint-chip">🗑 拖到底部红色区域关闭工作区</span>`
    : `<span class="hint-chip">📌 展开 Bubble Bar 时左侧导航栏自动让位（仿 AOSP Taskbar 联动）</span>
       <span class="hint-chip">🔀 切换画师气泡，自动恢复各自独立的作品呈现模式（侧栏 / 悬浮 / 1:1 / 穹顶）</span>
       <span class="hint-chip">🫧 点击空白处收起（不销毁）；点气泡右上角 × 或拖到底部才关闭</span>`;

  renderTopBar();
  renderMainBody();
  renderNavDock();
  renderBubbleBar();
  renderOverflow();
  renderInspector();
}

function renderTopBar() {
  const ws = getActiveWs();
  const titleEl = document.getElementById('topbarTitle');
  const badgeEl = document.getElementById('topbarBadge');
  const pillsEl = document.getElementById('presModePills');
  const backBtn = document.getElementById('btnBackFeed');

  if (state.viewMode === 'feed' || !ws) {
    titleEl.textContent = 'Ptilo · 发现与关注';
    badgeEl.textContent = `${state.workspaces.length} 个后台工作区`;
    pillsEl.style.display = 'none';
    backBtn.style.display = 'none';
  } else {
    const artist = getArtist(ws.artistId);
    titleEl.textContent = `${artist.name} (${ws.workspaceId})`;
    badgeEl.textContent = PRES_LABELS[ws.presentationState];
    pillsEl.style.display = 'flex';
    backBtn.style.display = 'inline-flex';
    pillsEl.querySelectorAll('.mode-pill').forEach(p => {
      p.classList.toggle('active', p.dataset.pres === ws.presentationState);
    });
  }
}

function renderMainBody() {
  const body = document.getElementById('appBody');
  const ws = getActiveWs();

  if (state.viewMode === 'feed' || !ws) {
    body.innerHTML = `<div class="feed-view">
      <div class="feed-hero">
        <div>
          <h2>画师工作区入口</h2>
          <p>点击任意画师打开或切回工作区；点“新实例”可对同一画师创建独立工作区验证 ID 隔离。</p>
        </div>
        <span class="topbar-badge">活动工作区：${state.workspaces.length}</span>
      </div>
      <div class="artist-grid">
        ${ARTISTS.map(a => {
          const count = state.workspaces.filter(w => w.artistId === a.id).length;
          return `<div class="artist-card">
            <div class="artist-card-head">
              <div style="width:42px;height:42px;border-radius:14px;overflow:hidden;flex-shrink:0;">${makeAvatarSVG(a)}</div>
              <div class="artist-card-meta">
                <h3>${a.name}</h3>
                <span>${a.handle}${count ? ` · 已开 ${count} 个` : ''}</span>
              </div>
            </div>
            <div class="card-actions">
              <button class="mini-btn" onclick="openArtistWorkspace('${a.id}', false)">${count ? '切回' : '打开'}</button>
              <button class="mini-btn tonal" onclick="openArtistWorkspace('${a.id}', true)">+ 新实例</button>
            </div>
          </div>`;
        }).join('')}
      </div>
    </div>`;
    return;
  }

  const artist = getArtist(ws.artistId);
  const activeTab = ws.artworkTabs.find(t => t.workId === ws.activeWorkId) || null;
  const activeWork = activeTab ? artist.works.find(w => w.id === activeTab.workId) : null;

  body.innerHTML = `<div class="ws-container pres-${ws.presentationState}">
    <div class="ws-gallery-pane" id="wsGalleryPane">
      <div class="ws-artist-banner">
        <div class="ws-artist-info">
          <div style="width:46px;height:46px;border-radius:16px;overflow:hidden;flex-shrink:0;">${makeAvatarSVG(artist)}</div>
          <div>
            <h2>${artist.name}</h2>
            <p>${artist.handle} · ${ws.artworkTabs.length} 个已打开作品标签</p>
          </div>
        </div>
        <span class="ws-id-tag">${ws.workspaceId} · ${PRES_LABELS[ws.presentationState]}</span>
      </div>
      <div class="art-grid">
        ${artist.works.map(w => {
          const opened = ws.artworkTabs.some(t => t.workId === w.id);
          return `<div class="art-thumb ${opened ? 'opened' : ''}" onclick="openArtworkInActiveWs('${w.id}')">
            ${makeArtSVG(artist, w, 0)}
            <div class="art-thumb-meta">
              <div class="title">${w.title}</div>
              <div class="sub">#${w.id} · ${w.pages}P ${opened ? '· 已在详情中' : ''}</div>
            </div>
          </div>`;
        }).join('')}
      </div>
    </div>
    ${activeWork ? `
      ${ws.presentationState === 'floating' ? `<div class="detail-backdrop" onclick="closeAllDetailOverlay()"></div>` : ''}
      <section class="detail-pane">
        <div class="artwork-tabs">
          ${ws.artworkTabs.map(t => {
            const w = artist.works.find(x => x.id === t.workId);
            return `<button class="art-tab ${t.workId === ws.activeWorkId ? 'active' : ''}" onclick="openArtworkInActiveWs('${t.workId}')">
              <span>#${w.id} ${w.title.slice(0, 6)}</span>
              <span class="tab-x" onclick="event.stopPropagation(); closeArtworkTab('${t.workId}')">×</span>
            </button>`;
          }).join('')}
        </div>
        <div class="detail-scroll">
          <div class="detail-canvas-wrap">
            <div class="peek-strip">
              ${Array.from({ length: activeWork.pages }).map((_, i) => `
                <div class="peek-slide ${i === activeTab.pageIdx ? 'active' : ''}" onclick="setActivePage(${i})">
                  ${makeArtSVG(artist, activeWork, i)}
                </div>
              `).join('')}
            </div>
          </div>
          <div class="detail-head">
            <div>
              <h3>${activeWork.title}</h3>
              <p style="font-size:12px;color:var(--md-on-surface-variant);margin-top:2px;">
                作品 #${activeWork.id} · 当前第 ${activeTab.pageIdx + 1}/${activeWork.pages} 页 · 呈现模式：${PRES_LABELS[ws.presentationState]}
              </p>
            </div>
            <button class="mode-pill" onclick="closeArtworkTab('${activeWork.id}')">收起详情</button>
          </div>
          <div class="detail-tags">
            ${activeWork.tags.map(t => `<span class="tag-chip">#${t}</span>`).join('')}
          </div>
        </div>
      </section>
    ` : ''}
  </div>`;

  // Restore scroll position
  const gp = document.getElementById('wsGalleryPane');
  if (gp) {
    gp.scrollTop = ws.scrollTop;
    gp.onscroll = () => { ws.scrollTop = gp.scrollTop; };
  }
}

function closeAllDetailOverlay() {
  const ws = getActiveWs();
  if (!ws) return;
  ws.activeWorkId = null;
  logEvent(`${ws.workspaceId} 暂时收起悬浮详情（保留标签）`);
  render();
}

function setActivePage(i) {
  const ws = getActiveWs();
  if (!ws) return;
  const tab = ws.artworkTabs.find(t => t.workId === ws.activeWorkId);
  if (tab) { tab.pageIdx = i; render(); }
}

function renderNavDock() {
  const dock = document.getElementById('navDock');
  // AOSP Taskbar coordination: hide primary dock when Bubble Bar is expanded (or in Dome mode)
  const shouldHide = state.barState === 'expanded' || (state.viewMode === 'workspace' && getActiveWs()?.presentationState === 'dome');
  dock.classList.toggle('dock-hidden', shouldHide);
  dock.querySelectorAll('.dock-item').forEach(btn => {
    const isFeed = btn.dataset.nav === 'feed' || btn.dataset.nav === 'following';
    btn.classList.toggle('active', (state.viewMode === 'feed' && btn.dataset.nav === 'feed') || (state.viewMode === 'workspace' && btn.dataset.nav === 'workspace'));
  });
}

function renderBubbleBar() {
  const host = document.getElementById('bubbleHost');
  const scrim = document.getElementById('bubbleScrim');
  scrim.classList.toggle('visible', state.barState === 'expanded');

  if (state.device === 'phone') {
    if (state.barState === 'expanded') {
      host.style.left = '14px';
      host.style.right = '14px';
      host.style.top = 'auto';
      host.style.bottom = '18px';
    } else {
      host.style.bottom = 'auto';
      host.style.top = `${state.phonePos.y}px`;
      if (state.phonePos.side === 'left') {
        host.style.left = '10px'; host.style.right = 'auto';
      } else {
        host.style.right = '10px'; host.style.left = 'auto';
      }
    }
  } else {
    host.style.left = 'auto'; host.style.top = 'auto';
    host.style.right = '18px'; host.style.bottom = '14px';
  }

  if (state.workspaces.length === 0) {
    host.innerHTML = `<div class="bubble-pill state-stashed" onclick="state.viewMode='feed';render()">
      <span class="stash-count">+ 打开画师工作区</span>
    </div>`;
    return;
  }

  if (state.barState === 'stashed') {
    host.innerHTML = `<div class="bubble-pill state-stashed" id="bubblePill" title="点击展开气泡栏">
      <span class="stash-handle-bar"></span>
      <span class="stash-count">${state.workspaces.length}</span>
    </div>`;
    bindBubbleInteractions();
    return;
  }

  // Order workspaces so selected is prominent
  const list = state.workspaces;
  if (state.barState === 'collapsed') {
    const visible = list.slice(0, MAX_VISIBLE_COLLAPSED);
    const extra = Math.max(0, list.length - MAX_VISIBLE_COLLAPSED);
    host.innerHTML = `<div class="bubble-pill state-collapsed" id="bubblePill" title="点击展开 · 手机长按呼出 Halo 菜单">
      ${visible.map(ws => renderBubbleAvatar(ws, false)).join('')}
      ${extra > 0 ? `<span class="collapsed-more">+${extra}</span>` : ''}
    </div>`;
    bindBubbleInteractions();
    return;
  }

  // Expanded state
  const visible = list.slice(0, MAX_VISIBLE_EXPANDED);
  const overflowCount = Math.max(0, list.length - MAX_VISIBLE_EXPANDED);
  host.innerHTML = `<div class="bubble-pill state-expanded" id="bubblePill">
    ${visible.map(ws => renderBubbleAvatar(ws, true)).join('')}
    ${overflowCount > 0 ? `<button class="b-action-btn" id="btnOverflow" title="溢出工作区列表">+${overflowCount}</button>` : ''}
    <button class="b-action-btn" id="btnAddWs" title="去发现页新建工作区">+</button>
    <button class="b-action-btn" id="btnStash" title="收起为把手（不关闭工作区）">⌵</button>
  </div>`;
  bindBubbleInteractions();
}

function renderBubbleAvatar(ws, interactive) {
  const artist = getArtist(ws.artistId);
  const dupCount = state.workspaces.filter(x => x.artistId === ws.artistId).length;
  const badge = dupCount > 1 ? ws.workspaceId.replace('ws-', '#') : '';
  const selected = ws.workspaceId === state.selectedWorkspaceId && state.viewMode === 'workspace';
  return `<div class="b-item ${selected ? 'selected' : ''} ${ws.dormant ? 'dormant' : ''}"
    data-wsid="${ws.workspaceId}"
    title="${artist.name} (${ws.workspaceId}) · ${PRES_LABELS[ws.presentationState]}${ws.dormant ? ' · LRU休眠' : ''}">
    <div class="b-avatar">${makeAvatarSVG(artist, badge)}</div>
    <span class="b-dot">${ws.artworkTabs.length}</span>
    ${interactive ? `<button class="b-close" data-close="${ws.workspaceId}" title="关闭此工作区">×</button>` : ''}
  </div>`;
}

function renderOverflow() {
  const pop = document.getElementById('overflowPopover');
  const overflowList = state.workspaces.slice(MAX_VISIBLE_EXPANDED);
  pop.classList.toggle('open', state.overflowOpen && overflowList.length > 0);
  if (!state.overflowOpen) return;
  pop.innerHTML = `<div style="font-size:11.5px;font-weight:800;color:var(--md-primary);padding:2px 4px;">
      溢出工作区（超出 5 个气泡上限）
    </div>` + overflowList.map(ws => {
      const a = getArtist(ws.artistId);
      return `<div class="overflow-row" onclick="selectWorkspace('${ws.workspaceId}', true)">
        <div class="overflow-row-left">
          <div style="width:32px;height:32px;border-radius:10px;overflow:hidden;flex-shrink:0;">${makeAvatarSVG(a)}</div>
          <div style="min-width:0;">
            <div class="name">${a.name} (${ws.workspaceId})</div>
            <div class="meta">${PRES_LABELS[ws.presentationState]} · ${ws.dormant ? 'LRU休眠' : '活跃'}</div>
          </div>
        </div>
        <button class="mode-pill" onclick="event.stopPropagation();dismissWorkspace('${ws.workspaceId}')">关闭</button>
      </div>`;
    }).join('');
}

function renderInspector() {
  const ws = getActiveWs();
  const grid = document.getElementById('barStateGrid');
  grid.innerHTML = `
    <div class="kv-box"><div class="k">BubbleBar 状态</div><div class="v">${state.barState.toUpperCase()}</div></div>
    <div class="kv-box"><div class="k">设备形态</div><div class="v">${state.device === 'tablet' ? 'Tablet / Fold' : 'Phone Stack'}</div></div>
    <div class="kv-box"><div class="k">总工作区 / 溢出</div><div class="v">${state.workspaces.length} / ${Math.max(0, state.workspaces.length - MAX_VISIBLE_EXPANDED)}</div></div>
    <div class="kv-box"><div class="k">当前呈现模式</div><div class="v">${ws ? PRES_LABELS[ws.presentationState] : '无 (发现流)'}</div></div>
  `;

  const tree = document.getElementById('wsTree');
  tree.innerHTML = state.workspaces.map(w => {
    const a = getArtist(w.artistId);
    const active = w.workspaceId === state.selectedWorkspaceId && state.viewMode === 'workspace';
    return `<div class="ws-node ${active ? 'active' : ''} ${w.dormant ? 'dormant' : ''}" onclick="selectWorkspace('${w.workspaceId}', false)">
      <div class="ws-node-top">
        <span>${w.workspaceId} · ${a.name}</span>
        <span>${w.dormant ? '💤 LRU休眠' : '● 活跃'}</span>
      </div>
      <div class="ws-node-sub">
        呈现: ${PRES_LABELS[w.presentationState]} · 标签: [${w.artworkTabs.map(t => '#' + t.workId).join(', ') || '无'}]
      </div>
    </div>`;
  }).join('') || '<div style="font-size:12px;color:var(--md-on-surface-variant);">暂无打开的工作区</div>';

  document.getElementById('eventLog').innerHTML = state.logs.map(l => `<div class="log-item">${l}</div>`).join('');
}

// ==================== Pointer / Drag / Long-Press Halo Interactions ====================
function bindBubbleInteractions() {
  const pill = document.getElementById('bubblePill');
  if (!pill) return;

  if (state.barState === 'stashed') {
    pill.onclick = () => setBarState('collapsed');
    return;
  }

  if (state.barState === 'collapsed') {
    let startX = 0, startY = 0, dragged = false, holdTimer = null, haloTriggered = false;
    const host = document.getElementById('bubbleHost');
    const frame = document.getElementById('deviceFrame');

    pill.onpointerdown = (e) => {
      startX = e.clientX; startY = e.clientY; dragged = false; haloTriggered = false;
      if (state.device === 'phone') {
        holdTimer = setTimeout(() => {
          if (!dragged) {
            haloTriggered = true;
            openHaloMenu();
          }
        }, 380);
      }
      const rect = frame.getBoundingClientRect();
      const onMove = (ev) => {
        const dx = ev.clientX - startX, dy = ev.clientY - startY;
        if (Math.hypot(dx, dy) > 8 && state.device === 'phone') {
          dragged = true;
          clearTimeout(holdTimer);
          const relY = Math.max(72, Math.min(rect.height - 96, ev.clientY - rect.top - 24));
          const relX = ev.clientX - rect.left;
          host.style.transition = 'none';
          host.style.top = `${relY}px`;
          host.style.left = `${Math.max(8, Math.min(rect.width - 110, relX - 45))}px`;
          host.style.right = 'auto';
        }
      };
      const onUp = (ev) => {
        clearTimeout(holdTimer);
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        if (dragged && state.device === 'phone') {
          host.style.transition = '';
          const relX = ev.clientX - rect.left;
          const relY = Math.max(72, Math.min(rect.height - 96, ev.clientY - rect.top - 24));
          state.phonePos.side = relX < rect.width / 2 ? 'left' : 'right';
          state.phonePos.y = relY;
          logEvent(`手机悬浮栈吸附至${state.phonePos.side === 'left' ? '左' : '右'}侧边缘`);
          renderBubbleBar();
        } else if (!haloTriggered) {
          setBarState('expanded');
        }
      };
      window.addEventListener('pointermove', onMove);
      window.addEventListener('pointerup', onUp);
    };
    return;
  }

  // Expanded state item clicks, close buttons, and drag-to-dismiss
  pill.querySelectorAll('.b-close').forEach(btn => {
    btn.onclick = (e) => { e.stopPropagation(); dismissWorkspace(btn.dataset.close); };
  });

  pill.querySelectorAll('.b-item').forEach(item => {
    item.onpointerdown = (e) => {
      if (e.target.closest('.b-close')) return;
      const wsId = item.dataset.wsid;
      const startX = e.clientX, startY = e.clientY;
      let dragging = false;
      const dz = document.getElementById('dismissZone');
      const frame = document.getElementById('deviceFrame');

      const onMove = (ev) => {
        const dx = ev.clientX - startX, dy = ev.clientY - startY;
        if (Math.hypot(dx, dy) > 10) {
          dragging = true;
          dz.classList.add('visible');
          item.style.transform = `translate(${dx}px, ${dy}px) scale(1.08)`;
          item.style.zIndex = '50';
          const dzRect = dz.getBoundingClientRect();
          const hit = ev.clientX >= dzRect.left - 18 && ev.clientX <= dzRect.right + 18 && ev.clientY >= dzRect.top - 18 && ev.clientY <= dzRect.bottom + 18;
          dz.classList.toggle('hot', hit);
        }
      };
      const onUp = (ev) => {
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        const wasHot = dz.classList.contains('hot');
        dz.classList.remove('visible', 'hot');
        item.style.transform = '';
        item.style.zIndex = '';
        if (dragging && wasHot) {
          dismissWorkspace(wsId);
        } else if (!dragging) {
          selectWorkspace(wsId, state.device === 'phone');
        }
      };
      window.addEventListener('pointermove', onMove);
      window.addEventListener('pointerup', onUp);
    };
  });

  const btnOverflow = document.getElementById('btnOverflow');
  if (btnOverflow) btnOverflow.onclick = () => { state.overflowOpen = !state.overflowOpen; renderOverflow(); };
  const btnAdd = document.getElementById('btnAddWs');
  if (btnAdd) btnAdd.onclick = () => { state.viewMode = 'feed'; state.barState = 'collapsed'; render(); };
  const btnStash = document.getElementById('btnStash');
  if (btnStash) btnStash.onclick = () => setBarState('stashed');
}

function openHaloMenu() {
  const menu = document.getElementById('haloMenu');
  const frame = document.getElementById('deviceFrame');
  const x = state.phonePos.side === 'left' ? 115 : frame.clientWidth - 115;
  const y = Math.max(150, Math.min(frame.clientHeight - 130, state.phonePos.y + 20));
  menu.style.left = `${x}px`;
  menu.style.top = `${y}px`;
  menu.querySelectorAll('.halo-node').forEach(n => n.remove());

  const items = state.workspaces.slice(0, 6);
  items.forEach((ws, idx) => {
    const angle = (Math.PI * 2 * idx) / items.length - Math.PI / 2;
    const nx = 85 + Math.cos(angle) * 60;
    const ny = 85 + Math.sin(angle) * 60;
    const node = document.createElement('button');
    node.className = 'halo-node';
    node.style.left = `${nx}px`;
    node.style.top = `${ny}px`;
    node.innerHTML = makeAvatarSVG(getArtist(ws.artistId));
    node.title = getArtist(ws.artistId).name;
    node.onclick = () => { menu.classList.remove('open'); selectWorkspace(ws.workspaceId, true); };
    menu.appendChild(node);
  });
  menu.classList.add('open');
  logEvent('长按呼出 Halo 环形快捷切换菜单');
  const closeHalo = (ev) => {
    if (!menu.contains(ev.target)) {
      menu.classList.remove('open');
      window.removeEventListener('pointerdown', closeHalo);
    }
  };
  setTimeout(() => window.addEventListener('pointerdown', closeHalo), 30);
}

// ==================== Wire Global Controls ====================
document.querySelectorAll('#deviceSeg .seg-btn').forEach(b => {
  b.onclick = () => { state.device = b.dataset.device; state.overflowOpen = false; logEvent(`切换设备形态 -> ${state.device}`); render(); };
});
document.querySelectorAll('#barStateSeg .seg-btn').forEach(b => {
  b.onclick = () => setBarState(b.dataset.bstate);
});
document.getElementById('btnToggleTheme').onclick = () => {
  const html = document.documentElement;
  html.dataset.theme = html.dataset.theme === 'dark' ? 'light' : 'dark';
};
document.getElementById('btnToggleInspector').onclick = () => {
  document.getElementById('inspectorPanel').classList.toggle('hidden');
};
document.getElementById('btnBackFeed').onclick = () => {
  state.viewMode = 'feed';
  logEvent('返回发现流（所有工作区保留在气泡中）');
  render();
};
document.querySelectorAll('#presModePills .mode-pill').forEach(p => {
  p.onclick = () => {
    const ws = getActiveWs();
    if (!ws) return;
    ws.presentationState = p.dataset.pres;
    if (!ws.activeWorkId && ws.artworkTabs[0]) ws.activeWorkId = ws.artworkTabs[0].workId;
    logEvent(`${ws.workspaceId} 呈现模式 -> ${PRES_LABELS[ws.presentationState]}`);
    render();
  };
});
document.getElementById('bubbleScrim').onclick = () => setBarState('collapsed');
document.querySelectorAll('#navDock .dock-item').forEach(btn => {
  btn.onclick = () => {
    if (btn.dataset.nav === 'workspace') {
      if (state.workspaces.length) selectWorkspace(state.selectedWorkspaceId || state.workspaces[0].workspaceId, false);
      else showToast('当前没有打开的工作区，请先从发现流打开画师');
    } else {
      state.viewMode = 'feed';
      render();
    }
  };
});
document.getElementById('btnSpawnDup').onclick = () => openArtistWorkspace(ARTISTS[0].id, true);
document.getElementById('btnSpawnOverflow').onclick = () => {
  while (state.workspaces.length < 7) {
    const a = ARTISTS[state.workspaces.length % ARTISTS.length];
    const modes = ['sidebar', 'floating', 'split', 'dome'];
    state.workspaces.push(createWorkspaceObj(a, modes[state.workspaces.length % 4]));
  }
  updateLruDormancy();
  state.barState = 'expanded';
  logEvent('已填充至 7 个工作区，触发 +2 溢出与 LRU 休眠');
  showToast('已创建 7 个工作区：超出 5 个进入溢出列表，后 3 个进入 LRU 休眠');
  render();
};

updateLruDormancy();
logEvent('原型初始化：4 个独立画师工作区，各有不同详情呈现模式');
render();
