// Usage from the project root: NODE_PATH=<install>/node_modules node tools/store/render_play.cjs
const { Resvg } = require('@resvg/resvg-js');
const fs = require('node:fs');
const path = require('node:path');
const out = path.resolve('artifacts/store/google-play');
fs.mkdirSync(out, {recursive:true});
const icon = fs.readFileSync('android/app/src/main/res/drawable/daybreak_icon.xml','utf8');
const paths = [...icon.matchAll(/android:pathData="([^"]+)"/g)].map(match=>match[1]);
if (paths.length !== 3) throw Error("Unexpected launcher vector");
const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 108 108">
  <rect width="108" height="108" fill="#161B20"/>
  <path d="${paths[1]}" fill="#FFC877"/>
  <path d="${paths[2]}" fill="none" stroke="#FFC877" stroke-width="4" stroke-linecap="round"/>
</svg>`;
fs.writeFileSync(path.join(out, 'icon.png'), new Resvg(svg).render().asPng());
const feature = new Resvg(fs.readFileSync(path.join(__dirname, 'play-feature.svg')), {font:{loadSystemFonts:true}}).render();
if (feature.width !== 1024 || feature.height !== 500) throw Error("Wrong feature graphic dimensions");
fs.writeFileSync(path.join(out, 'feature.png'), feature.asPng());
