// Run at the repository root after capturing native screens. See store/README.md.
const fs = require('node:fs');
const path = require('node:path');
const {createHash} = require('node:crypto');
const {PNG} = require('pngjs');
const {zipSync, unzipSync} = require('fflate');
const listing = require('../../store/en-US/listing.json');
const out = path.resolve('artifacts/store');
const files = {};
const hashes = new Set();
const sha = data => createHash('sha256').update(data).digest('hex');
const views = ['01-missions','02-math','03-color','04-memory','05-sleep','06-routine','07-alarms'];

function include(name, bytes) {
    if (Object.hasOwn(files, name) || !bytes.length) throw Error('Invalid file ' + name);
    files[name] = Buffer.from(bytes);
}
function field(name, value, limit, countBytes = false) {
    if (typeof value !== 'string' || !value.trim()) throw Error('Missing ' + name);
    const text = value.trim();
    const size = countBytes ? Buffer.byteLength(text) : [...text].length;
    if (size > limit) throw Error(name + ' over limit ' + limit);
    console.log(name, size, '/', limit);
    include(name + '.txt', text);
}
function image(name, source, width, height, rgba = false) {
    const raw = fs.readFileSync(source);
    const png = PNG.sync.read(raw);
    if (png.width !== width || png.height !== height || raw[24] !== 8) {
        throw Error('Unexpected dimensions or bit depth for ' + source);
    }
    for (let i = 3; i < png.data.length; i += 4) {
        if (png.data[i] !== 255) throw Error('Non-opaque pixel in ' + source);
    }
    const key = sha(png.data);
    if (hashes.has(key)) throw Error('Repeated image at ' + source);
    hashes.add(key);
    // Strip only unused opacity channels. Keep existing RGB files and embedded profiles intact.
    const type = rgba ? 6 : 2;
    const bytes = raw[25] === type ? raw : PNG.sync.write(png, {inputColorType:6, colorType:type});
    if (bytes[25] !== type || !Buffer.from(PNG.sync.read(bytes).data).equals(png.data)) {
        throw Error('Pixel mismatch in ' + name);
    }
    if (rgba && bytes.length > 1024 * 1024) throw Error('Play icon too large');
    include(name, bytes);
}

for (const [platform, info] of [['app-store',listing.apple],['google-play',listing.play]]) {
    const dir = platform + '/en-US/';
    field(dir+'name', listing.name, 30);
    field(dir+'description', [...listing.description, info.platformNote].join('\n\n'), 4000);
}
field('google-play/en-US/short_description', listing.play.shortDescription, 80);
field('app-store/en-US/subtitle', listing.apple.subtitle, 30);
field('app-store/en-US/keywords', listing.apple.keywords, 100, true);
field('app-store/en-US/promotional_text', listing.apple.promo, 170);

require('./render_play.cjs');
image('google-play/icon.png', path.join(out, 'google-play/icon.png'), 512, 512, true);
image('google-play/feature.png', path.join(out, 'google-play/feature.png'), 1024, 500);
for (const slug of views) {
    image('google-play/screenshots/'+slug+'.png', '.scratch/captures/'+slug+'.png', 1080, 1920);
    image('app-store/screenshots/'+slug+'.png', '.scratch/ios-captures/'+slug+'.png', 1320, 2868);
}
for (const file of ['PRIVACY.md','SECURITY.md','docs/TESTING.md','docs/FEATURES.md','docs/RELEASE.md']) {
    include(file, fs.readFileSync(file));
}
if (process.argv.includes('--demos')) {
    for (const name of ['microphone','alarm']) {
        const mp4 = fs.readFileSync('.scratch/'+name+'.mp4');
        if (mp4.subarray(4,8).toString() !== 'ftyp') throw Error('Expected an MP4 for ' + name);
        include('google-play/declarations/' + name + '.mp4', mp4);
    }
}
include('README.md', fs.readFileSync('store/kit.md'));
include('review.md', fs.readFileSync('store/en-US/review.md'));
include('support.md', fs.readFileSync('store/en-US/support.md'));
include('SHA256SUMS.txt', Object.keys(files).sort().map(name => sha(files[name])+'  '+name+'\n').join(''));
const archive = zipSync(files, {level: 1});
const test = unzipSync(archive);
for (const [name, bytes] of Object.entries(files)) {
    if (!bytes.equals(test[name])) throw Error('ZIP verification failed for ' + name);
    const file = path.join(out, name);
    fs.mkdirSync(path.dirname(file), {recursive:true});
    fs.writeFileSync(file, bytes);
}
// Only explicitly included files can enter the archive, even in a reused output directory.
fs.writeFileSync('artifacts/Daybreak-0.1.0-store-kit.zip', archive);
console.log('Verified', hashes.size, 'distinct images and', Object.keys(files).length, 'files including checksums.');
console.log('Private draft only. See README.md inside the kit for release gates.');
