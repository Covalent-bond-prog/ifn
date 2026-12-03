import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const ASSETS = path.resolve('src/main/resources/assets/ifn');
const DATA = path.resolve('src/main/resources/data/ifn');

const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body));
  return Buffer.concat([len, body, crc]);
}

function png(width, height, rgba) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  const raw = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (width * 4 + 1)] = 0;
    rgba.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

function hex(c) {
  const n = parseInt(c.replace('#', ''), 16);
  return [(n >> 16) & 0xff, (n >> 8) & 0xff, n & 0xff];
}

function makeTexture(base, accent = null, motif = 'diag') {
  const [r, g, b] = hex(base);
  const [ar, ag, ab] = accent ? hex(accent) : [Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40)];
  const w = 16, h = 16;
  const buf = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      let rr = r, gg = g, bb = b;
      const edge = x === 0 || y === 0 || x === 15 || y === 15;
      if (edge) { rr = Math.max(0, r - 60); gg = Math.max(0, g - 60); bb = Math.max(0, b - 60); }
      if (motif === 'diag' && ((x + y) % 7 === 0) && !edge) { rr = ar; gg = ag; bb = ab; }
      if (motif === 'screen' && x > 3 && x < 12 && y > 3 && y < 12) { rr = ar; gg = ag; bb = ab; }
      if (motif === 'port' && x > 5 && x < 10 && y > 5 && y < 10) { rr = ar; gg = ag; bb = ab; }
      if (motif === 'grid' && (x % 4 === 0 || y % 4 === 0)) { rr = Math.max(0, r - 25); gg = Math.max(0, g - 25); bb = Math.max(0, b - 25); }
      const i = (y * w + x) * 4;
      buf[i] = rr; buf[i + 1] = gg; buf[i + 2] = bb; buf[i + 3] = 255;
    }
  }
  return png(w, h, buf);
}

const FORMED_VARIANTS = new Set([
  'factory_casing',
  'factory_router_l3', 'factory_router_l6', 'factory_router_l9', 'factory_router_max',
  'factory_dhcp',
  'energy_input_hatch', 'energy_output_hatch',
  'factory_drive', 'memory_slot',
  'factory_controller_panel',
]);

function makeFormedTexture(base, accent) {
  const [r, g, b] = hex(base);
  const [ar, ag, ab] = accent ? hex(accent) : [Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60)];
  const w = 16, h = 16;
  const buf = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      let rr = Math.round(r * 0.55), gg = Math.round(g * 0.55), bb = Math.round(b * 0.55);
      const edge = x === 0 || y === 0 || x === 15 || y === 15;
      if (edge) { rr = Math.max(0, rr - 25); gg = Math.max(0, gg - 25); bb = Math.max(0, bb - 25); }
      if (x === 1 || y === 1 || x === 14 || y === 14) { rr = ar; gg = ag; bb = ab; }
      if ((y === 7 || y === 8) && x > 2 && x < 13) { rr = ar; gg = ag; bb = ab; }
      if ((x === 4 || x === 11) && y > 2 && y < 13 && (y % 3 !== 0)) { rr = Math.min(255, ar); gg = Math.min(255, ag); bb = Math.min(255, ab); }
      const i = (y * w + x) * 4;
      buf[i] = rr; buf[i + 1] = gg; buf[i + 2] = bb; buf[i + 3] = 255;
    }
  }
  return png(w, h, buf);
}

const BLOCKS = [
  ['factory_casing',       '#6b6f76', null,      'diag'],
  ['factory_router_l3',    '#1f6f78', '#7fe0d0', 'port'],
  ['factory_router_l6',    '#2a8f8a', '#9ff0e0', 'port'],
  ['factory_router_l9',    '#35b09a', '#c0fff0', 'port'],
  ['factory_router_max',   '#46d0b0', '#e0ffff', 'port'],
  ['factory_dhcp',         '#7a5fa0', '#d0b0ff', 'port'],
  ['energy_input_hatch',   '#c47a20', '#ffd080', 'port'],
  ['energy_output_hatch',  '#ffb020', '#fff0b0', 'port'],
  ['factory_drive',        '#4a4f57', '#9aa0aa', 'screen'],
  ['memory_slot',          '#5a4a7a', '#b090e0', 'screen'],
  ['factory_controller_panel',     '#203040', '#40c0ff', 'screen'],
  ['factory_floor',        '#3a3f45', '#5a6068', 'grid'],
  ['factory_cable',        '#304050', '#60a0d0', 'diag'],
  ['pool_controller',      '#2f5a8a', '#80b0ff', 'screen'],
  ['pool_storage',         '#3a6a9a', '#90c0ff', 'grid'],
  ['pool_parallel',        '#4a7aaa', '#a0d0ff', 'grid'],
  ['memory_block',         '#6a4a9a', '#c0a0f0', 'grid'],
  ['network_router_l3',    '#1f6f78', '#7fe0d0', 'port'],
  ['network_router_l6',    '#2a8f8a', '#9ff0e0', 'port'],
  ['network_router_l9',    '#35b09a', '#c0fff0', 'port'],
  ['network_router_max',   '#46d0b0', '#e0ffff', 'port'],
  ['network_switch',       '#2f5a8a', '#80c0ff', 'grid'],
  ['network_dhcp',         '#8a5a2f', '#ffc080', 'grid'],
];

const ITEMS = [
  ['factory_disk_1k',  '#4a4f58', '#9aa6b4', 'screen'],
  ['factory_disk_4k',  '#4a5458', '#8ab4c8', 'screen'],
  ['factory_disk_16k', '#4a5860', '#70c8e0', 'screen'],
  ['factory_disk_64k', '#4a5c5a', '#60e0c0', 'screen'],
  ['factory_disk_256k','#545a4a', '#d0e060', 'screen'],
  ['factory_disk_1m',  '#5a5048', '#ffc860', 'screen'],
  ['memory_card_1k',   '#2a6a4a', '#ffd040', 'diag'],
  ['memory_card_4k',   '#2a6a52', '#e0d040', 'diag'],
  ['memory_card_16k',  '#2a6a5a', '#c0e050', 'diag'],
  ['memory_card_64k',  '#2a6a62', '#90f070', 'diag'],
  ['memory_card_256k', '#2a6a6a', '#60ffa0', 'diag'],
  ['program_data',     '#2a4a6a', '#80c0ff', 'diag'],
  ['ip_configurator',  '#a04040', '#ff9060', 'port'],
  ['wireless_terminal','#305070', '#60c0ff', 'screen'],
  ['network_tool',     '#305070', '#40ff90', 'port'],
  ['network_goggles',  '#3a4a6a', '#a0d0ff', 'grid'],
];

function title(id) {
  return id.split('_').map(s => s.charAt(0).toUpperCase() + s.slice(1)).join(' ');
}

function writeJson(file, obj) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(obj, null, 2) + '\n');
}

const FACING_BLOCKS = new Set([
  'network_router_l3', 'network_router_l6', 'network_router_l9', 'network_router_max',
]);

const CUSTOM_ASSETS = new Set(['factory_drive', 'memory_slot']);

let count = 0;
for (const [id, base, accent, motif] of BLOCKS) {
  if (CUSTOM_ASSETS.has(id)) {
    count++;
    continue;
  }
  const tex = path.join(ASSETS, 'textures/block', `${id}.png`);
  fs.mkdirSync(path.dirname(tex), { recursive: true });
  fs.writeFileSync(tex, makeTexture(base, accent, motif));
  if (FORMED_VARIANTS.has(id)) {
    const formedTex = path.join(ASSETS, 'textures/block', `${id}_formed.png`);
    fs.writeFileSync(formedTex, makeFormedTexture(base, accent));
    writeJson(path.join(ASSETS, 'models/block', `${id}_formed.json`),
      { parent: 'minecraft:block/cube_all', textures: { all: `ifn:block/${id}_formed` } });
    writeJson(path.join(ASSETS, 'blockstates', `${id}.json`), {
      variants: {
        'formed=false': { model: `ifn:block/${id}` },
        'formed=true': { model: `ifn:block/${id}_formed` },
      },
    });
  } else if (FACING_BLOCKS.has(id)) {
    const variants = {};
    for (const facing of ['north', 'east', 'south', 'west']) {
      variants[`facing=${facing}`] = { model: `ifn:block/${id}` };
    }
    writeJson(path.join(ASSETS, 'blockstates', `${id}.json`), { variants });
  } else {
    writeJson(path.join(ASSETS, 'blockstates', `${id}.json`), { variants: { '': { model: `ifn:block/${id}` } } });
  }
  writeJson(path.join(ASSETS, 'models/block', `${id}.json`), { parent: 'minecraft:block/cube_all', textures: { all: `ifn:block/${id}` } });
  writeJson(path.join(ASSETS, 'models/item', `${id}.json`), { parent: `ifn:block/${id}` });
  count++;
}

for (const [id] of BLOCKS) {
  writeJson(path.join(DATA, 'loot_table/blocks', `${id}.json`), {
    type: 'minecraft:block',
    pools: [{
      rolls: 1,
      bonus_rolls: 0,
      entries: [{ type: 'minecraft:item', name: `ifn:${id}` }],
      conditions: [{ condition: 'minecraft:survives_explosion' }],
    }],
  });
}

for (const [id, base, accent, motif] of ITEMS) {
  const tex = path.join(ASSETS, 'textures/item', `${id}.png`);
  fs.mkdirSync(path.dirname(tex), { recursive: true });
  fs.writeFileSync(tex, makeTexture(base, accent, motif));
  writeJson(path.join(ASSETS, 'models/item', `${id}.json`), { parent: 'minecraft:item/generated', textures: { layer0: `ifn:item/${id}` } });
  count++;
}

const DISPLAY = {
  factory_casing:          ['ME Integrated Factory Casing', 'ME 集成工厂机壳'],
  factory_router_l3:       ['ME Integrated Factory Router (L3)', 'ME 集成工厂路由器（L3）'],
  factory_router_l6:       ['ME Integrated Factory Router (L6)', 'ME 集成工厂路由器（L6）'],
  factory_router_l9:       ['ME Integrated Factory Router (L9)', 'ME 集成工厂路由器（L9）'],
  factory_router_max:      ['ME Integrated Factory Router (max)', 'ME 集成工厂路由器（max）'],
  factory_dhcp:            ['ME Integrated Factory DHCP Unit', 'ME 集成工厂 DHCP 单元'],
  energy_input_hatch:      ['ME Integrated Factory Energy Input', 'ME 集成工厂能源输入仓'],
  energy_output_hatch:     ['ME Integrated Factory Energy Output', 'ME 集成工厂能源输出仓'],
  factory_drive:           ['ME Integrated Factory Drive', 'ME 集成工厂驱动器'],
  memory_slot:             ['ME Integrated Factory Memory Slot', 'ME 集成工厂内存插槽'],
  factory_controller_panel:['ME Integrated Factory Controller Panel', 'ME 集成工厂控制器面板'],
  factory_floor:           ['ME Integrated Factory Floor', 'ME 集成工厂地板'],
  factory_cable:           ['ME Integrated Factory Cable', 'ME 集成工厂线缆'],
  pool_controller:         ['ME Integrated Factory Pool Controller', 'ME 集成工厂池化控制器'],
  pool_storage:            ['ME Integrated Factory Pool Storage', 'ME 集成工厂池化合成存储'],
  pool_parallel:           ['ME Integrated Factory Pool Parallel Unit', 'ME 集成工厂池化并行单元'],
  memory_block:            ['ME Integrated Factory Memory Block', 'ME 集成工厂内存方块'],
  factory_disk_1k:         ['ME Factory Disk (1K)', 'ME 集成工厂磁盘（1K）'],
  factory_disk_4k:         ['ME Factory Disk (4K)', 'ME 集成工厂磁盘（4K）'],
  factory_disk_16k:        ['ME Factory Disk (16K)', 'ME 集成工厂磁盘（16K）'],
  factory_disk_64k:        ['ME Factory Disk (64K)', 'ME 集成工厂磁盘（64K）'],
  factory_disk_256k:       ['ME Factory Disk (256K)', 'ME 集成工厂磁盘（256K）'],
  factory_disk_1m:         ['ME Factory Disk (1M)', 'ME 集成工厂磁盘（1M）'],
  memory_card_1k:          ['ME Factory Memory Card (1K)', 'ME 集成工厂内存卡（1K）'],
  memory_card_4k:          ['ME Factory Memory Card (4K)', 'ME 集成工厂内存卡（4K）'],
  memory_card_16k:         ['ME Factory Memory Card (16K)', 'ME 集成工厂内存卡（16K）'],
  memory_card_64k:         ['ME Factory Memory Card (64K)', 'ME 集成工厂内存卡（64K）'],
  memory_card_256k:        ['ME Factory Memory Card (256K)', 'ME 集成工厂内存卡（256K）'],
  program_data:            ['ME Integrated Factory Program Data', 'ME 集成工厂程序数据'],
  ip_configurator:         ['ME Integrated Factory Address Configurator', 'ME 集成工厂地址配置器'],
  wireless_terminal:       ['ME Integrated Factory Wireless Terminal', 'ME 集成工厂无线终端'],
  network_tool:            ['Network Configurator', '网络调配工具'],
  network_goggles:         ['Network Engineer Goggles', '网络工程师眼镜'],
  network_router_l3:       ['ME Router (L3)', 'ME 路由器（L3）'],
  network_router_l6:       ['ME Router (L6)', 'ME 路由器（L6）'],
  network_router_l9:       ['ME Router (L9)', 'ME 路由器（L9）'],
  network_router_max:      ['ME Router (max)', 'ME 路由器（max）'],
  network_switch:          ['ME Switch', 'ME 交换机'],
  network_dhcp:            ['ME DHCP Server', 'ME DHCP 服务器'],
};

const langEn = { 'itemGroup.ifn': 'ME Integrated Factory Network' };
const langZh = { 'itemGroup.ifn': 'ME 集成工厂网络' };

const EXTRA_LANG = {
  'block.ifn.root_controller_unit': ['Root Server Controller Unit', '根服务器控制器单元'],
  'ifn.jade.ip': ['Address: %s', '地址：%s'],
  'ifn.jade.subnet': ['Subnet: %s', '网段：%s'],
  'ifn.jade.leases': ['Leases: %s / %s', '已分配：%s / %s'],
  'ifn.jade.dhcp': ['Auto-assign: on', '自动分配：开'],
  'ifn.jade.channel': ['Channel: %s / %s', '频道：%s / %s'],
  'ifn.jade.deny.no_ip': ['Missing IP address', '缺少 IP 地址'],
  'ifn.jade.deny.not_leased': ['Address does not match lease', '地址与租约对不上'],
  'ifn.jade.deny.conflict': ['Address conflict', '地址冲突'],
  'ifn.jade.deny.no_authority': ['No device can hand out addresses', '网络里没有能发地址的设备'],
  'ifn.state.offline': ['Device offline', '设备离线'],
  'ifn.state.not_addressable': ['Device online, but not addressable', '设备在线，但不能寻址'],
  'ifn.state.no_uplink': ['Device online, but missing uplink', '设备在线，但缺少上行'],
  'ifn.state.online': ['Device online', '设备在线'],
  'ifn.state.duplicate': ['Device online, but the uplink has multiple occupants', '设备在线，但该上行有多个占用'],
  'ifn.key.storage_data': ['Stored Data', '存储数据'],
  'ifn.key.storage_data.desc': ['Bytes held by an integrated factory disk image', '集成工厂磁盘卷里存的字节'],
  'ifn.cell.factory_disk': ['ME Integrated Factory Disk', 'ME 集成工厂磁盘'],
  'config.jade.plugin_ifn.address_info': ['IFN Address Info', 'IFN 地址信息'],
  'config.jade.plugin_ifn.address_info.desc': [
    'Shows address, subnet and lease usage of IFN devices.',
    '显示 IFN 设备的地址、网段与租约占用。',
  ],
};
for (const [id] of BLOCKS) {
  const d = DISPLAY[id] ?? [title(id), title(id)];
  langEn[`block.ifn.${id}`] = d[0];
  langZh[`block.ifn.${id}`] = d[1];
}
for (const [id] of ITEMS) {
  const d = DISPLAY[id] ?? [title(id), title(id)];
  langEn[`item.ifn.${id}`] = d[0];
  langZh[`item.ifn.${id}`] = d[1];
}
for (const [key, d] of Object.entries(EXTRA_LANG)) {
  langEn[key] = d[0];
  langZh[key] = d[1];
}
function mergeLang(file, generated) {
  let existing = {};
  try {
    existing = JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch {
    existing = {};
  }
  return { ...existing, ...generated };
}

writeJson(path.join(ASSETS, 'lang/en_us.json'),
  mergeLang(path.join(ASSETS, 'lang/en_us.json'), langEn));
writeJson(path.join(ASSETS, 'lang/zh_cn.json'),
  mergeLang(path.join(ASSETS, 'lang/zh_cn.json'), langZh));

console.log(`generated ${count} textures + models, lang keys ${Object.keys(langEn).length}`);
