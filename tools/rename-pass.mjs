import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const RULES = [
  [/(?<!Factory)FactoryControllerPanelBlockEntity/g, 'FactoryControllerPanelBlockEntity'],
  [/(?<!Factory)FactoryControllerPanelBlock/g, 'FactoryControllerPanelBlock'],
  [/(?<!FACTORY_)FACTORY_CONTROLLER_PANEL/g, 'FACTORY_CONTROLLER_PANEL'],
  [/(?<!factory_)factory_controller_panel/g, 'factory_controller_panel'],
  [/ME 集成工厂控制器/g, 'ME 集成工厂控制器'],
];

const EXT = new Set(['.java', '.json', '.mjs', '.md']);
const SKIP = new Set(['build', 'run', '.gradle', '.git', 'node_modules']);

function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (SKIP.has(entry.name)) continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else out.push(full);
  }
  return out;
}

let changed = 0;
const renames = [];
for (const file of walk(ROOT)) {
  if (!EXT.has(path.extname(file))) continue;
  const before = fs.readFileSync(file, 'utf8');
  let after = before;
  for (const [re, to] of RULES) after = after.replace(re, to);
  if (after !== before) {
    fs.writeFileSync(file, after, 'utf8');
    changed++;
  }
  const base = path.basename(file);
  if (base.includes('factory_controller_panel')) {
    renames.push([file, path.join(path.dirname(file), base.replaceAll('factory_controller_panel', 'factory_controller_panel'))]);
  }
  if (base === 'FactoryControllerPanelBlock.java' || base === 'FactoryControllerPanelBlockEntity.java') {
    renames.push([file, path.join(path.dirname(file), base.replace('FactoryControllerPanelBlock', 'FactoryControllerPanelBlock'))]);
  }
}

for (const [from, to] of renames) {
  if (fs.existsSync(to)) {
    console.error(`目标已存在，跳过：${to}`);
    continue;
  }
  fs.renameSync(from, to);
}

console.log(`改了 ${changed} 个文件，重命名 ${renames.length} 个`);
for (const [from, to] of renames) console.log(`  ${path.relative(ROOT, from)} -> ${path.relative(ROOT, to)}`);
