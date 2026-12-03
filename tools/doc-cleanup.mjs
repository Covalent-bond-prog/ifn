import fs from 'node:fs';

const JOBS = [
  ['docs/design-v0.1.md', [
    ['- 控制器：4×2×2，底面 8 块必须全为地板。', '- ME 集成工厂控制器：4×2×2，底面 8 块必须全为地板。'],
    ['它是控制器里的模块', '它是 ME 集成工厂控制器里的模块'],
    ['工厂线缆只认路由器以外的控制器方块', '工厂线缆只认路由器以外的 ME 集成工厂控制器方块'],
    ['**机器身份挂在「控制器面板」物品上**', '**机器身份挂在「ME 集成工厂控制器面板」物品上**'],
    ['AE2 只在控制器上挂 1 个节点', 'AE2 只在 ME 集成工厂控制器上挂 1 个节点'],
    ['槽位默认按接入顺序分配，控制器内可改。', '槽位默认按接入顺序分配，ME 集成工厂控制器内可改。'],
    ['- 机器身份 = 控制器 UUID', '- 机器身份 = ME 集成工厂控制器 UUID'],
    ['路由器 = 方块，四档；控制器里固定两块。', '路由器 = 方块，四档；ME 集成工厂控制器里固定两块。'],
    ['- 控制器不参与记账', '- 应用能源 2 的控制器不参与记账'],
  ]],
  ['README.md', [
    ['- **机器身份**：控制器面板带 BlockEntity', '- **机器身份**：ME 集成工厂控制器面板带 BlockEntity'],
    ['- **控制器 4×2×2 校验**：右键控制器面板', '- **ME 集成工厂控制器 4×2×2 校验**：右键 ME 集成工厂控制器面板'],
  ]],
];

let failed = 0;
for (const [file, pairs] of JOBS) {
  let text = fs.readFileSync(file, 'utf8');
  for (const [from, to] of pairs) {
    const n = text.split(from).length - 1;
    if (n !== 1) {
      console.error(`FAIL ${file}: "${from.slice(0, 24)}..." 命中 ${n} 次`);
      failed++;
      continue;
    }
    text = text.replace(from, to);
  }
  fs.writeFileSync(file, text, 'utf8');
}
console.log(failed === 0 ? '全部命中一次，已写回' : `有 ${failed} 条没命中，未写回失败的条目`);
process.exit(failed === 0 ? 0 : 1);
