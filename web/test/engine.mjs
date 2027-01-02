// opens files, plays, writes in all formats, does random changes and undoes them, in a browser. Compare.java does the same in Java.
// node engine.mjs <site> <files> <commands> <result>, PARTS=4 to use several browsers at the same time
import fs from 'fs'; import { start } from './browser.mjs';
const [, , site, files, commandsFile, result] = process.argv;

let seed = 12345;
const random = n => { seed = (seed * 1103515245 + 12345) % 2147483648; return Math.floor(seed / 65536) % n; };
const pick = list => list[random(list.length)];
const makers = [
	() => ['right', 'false'], () => ['right', 'false'], () => ['left', 'false'], () => ['up'], () => ['down'], () => ['next-measure', 'false'], () => ['right', 'true'], () => ['right', 'true'],
	() => ['fret', random(20)], () => ['fret', random(13)], () => ['fret', random(5)], () => ['fret', random(35)], () => ['delete'], () => ['rest'], () => ['remove-beat'],
	() => ['duration', pick([1, 2, 4, 8, 16, 32, 64])], () => ['shorter'], () => ['longer'], () => ['dot'], () => ['double-dot'], () => ['tuplet', ...pick([[3, 2], [5, 4], [6, 4], [7, 4]])], () => ['tie'],
	() => ['velocity', pick([15, 47, 79, 95, 127])], () => ['semitone-up'], () => ['semitone-down'], () => ['string-up'], () => ['string-down'], () => ['transpose', pick([-5, 3, 12]), pick(['true', 'false'])],
	() => ['effect', pick(['dead', 'ghost', 'accent', 'heavy-accent', 'staccato', 'vibrato', 'slide', 'hammer', 'palm-mute', 'let-ring', 'tapping', 'slapping', 'popping', 'fade-in', 'tenuto', 'turn', 'slide-in-below', 'slide-out-up'])],
	() => ['bend', pick(['bend', 'bend-release', 'pre-bend', 'none']), pick([2, 4, 6])], () => ['tremolo-bar', pick(['dip', 'none']), pick([-2, -4])], () => ['harmonic', random(6)],
	() => ['grace', random(12), 1 + random(3), random(4), 'false', 'false'], () => ['trill', random(12), 16], () => ['tremolo-picking', pick([8, 16, 32])],
	() => ['mark', pick(['fermata', 'crescendo', 'slur', '8va', 'wah-open', 'golpe-finger'])], () => ['stroke', pick([1, -1])], () => ['pick', pick([1, -1])],
	() => ['chord', pick(['Am', 'C', 'G7']), pick(['0,1,2,2,0,-1', '0,1,0,2,3,-1', '3,3,0,0,2,3']), pick(['true', 'false'])], () => ['text', pick(['Solo', '', 'Été <&>'])],
	() => ['copy'], () => ['copy'], () => ['cut'], () => ['paste'], () => ['paste'], () => ['add-measures', pick(['before', 'after', 'end']), 1 + random(2)], () => ['remove-measures'],
	() => ['time-signature', ...pick([[3, 4], [4, 4], [6, 8], [5, 4]]), 'false'], () => ['tempo', pick([90, 133.5]), 4, 'false', pick(['true', 'false'])], () => ['key', random(15), 'false'], () => ['clef', 1 + random(4), 'false'],
	() => ['triplet-feel', 1 + random(3), 'false'], () => ['repeat-open'], () => ['repeat-close', random(3)], () => ['repeat-ending', random(4)], () => ['marker', pick(['Verse', ''])], () => ['line-break'],
	() => ['direction', pick(['segno', 'coda', 'da-capo', 'fine'])], () => ['add-track', pick([25, 33, 40, 0]), pick(['true', 'false']), 'New'], () => ['remove-track', 2], () => ['clone-track', 1], () => ['move-track', 1, 'down'],
	() => ['set-track', 1, 'Lead', 30, pick(['', '62,57,53,48,43,38', '64,59,55,50,45,40,35', '67,62,57,52']), random(3), pick(['true', 'false'])], () => ['lyrics', 1, 'one two-three', 1],
	() => ['mute', 1, random(2)], () => ['volume', 1, random(128)], () => ['effects', 1, pick(['', '1;on=1;drive.on=1;drive.type=high;cab.on=1;cab.type=file;cab.file=a%3bb.wav', '1;preset=rock;on=1;delay.on=1;delay.sync=8d'])], () => ['song', 'Title', 'Artist é', 'Album', 'a', '2026', '', '', '', 'two\\lines'], () => ['voice', random(2)], () => ['select-measure'], () => ['select-none'],
	() => ['undo'], () => ['undo'], () => ['redo'], () => ['digit', random(10)], () => ['digit', random(10)], () => ['track', 1 + random(3)], () => ['go-to', 1 + random(6)], () => ['song-end', 'false'], () => ['measure-end', 'true'],
];
const commands = Array.from({ length: +(process.env.COUNT || 150) }, () => pick(makers)().map(String));
commands.unshift(['copy']);	// nothing is kept from the previous file
fs.writeFileSync(commandsFile, commands.map(c => c.join('\t')).join('\n') + '\n');

const browsers = await Promise.all(Array.from({ length: +(process.env.PARTS || 4) }, () => start(site, { files })));
for (const browser of browsers) { await browser.open(); await browser.run(`window.commands = ${JSON.stringify(commands)}; window.T = ${function () {
	const clean = t => t.replace(/\s/g, ' '), O = OpenTabStudio, step = (h, n) => (Math.imul(31, h) + n) | 0;
	const code = t => { let h = 0; for (let i = 0; i < t.length; i ++) h = step(h, t.charCodeAt(i)); return h; };
	const canvas = document.createElement('canvas'); canvas.width = 900; canvas.height = 700; const context = canvas.getContext('2d');
	const play = () => { const e = O.prepare(-1, -1); let h = 7; for (let i = 0; i < e.length - 2; i ++) h = step(h, Math.round(e[i] * 1000)); return (e.length - 2) / 7 + ' ' + h + ' ' + Math.round(e[e.length - 1] * 1000); };
	const write = data => (new TextDecoder().decode(new Uint8Array(data.buffer || data)));
	return async name => {
		const lines = [], data = new Int8Array(await (await fetch('/files/' + encodeURIComponent(name))).arrayBuffer()), opened = JSON.parse(O.open(data));
		if (opened.error) return { text: `${name}\topen\tERROR\n`, paint: '' };
		lines.push(['open', clean(opened.summary)], ['play', play()]);
		const own = O.save('tg'); let paint = '', errors = [];
		const saveAll = suffix => { const list = []; for (const f of ['tg', 'gp', 'gp5', 'gp4', 'gp3', 'mid', 'tab', 'ly', 'musicxml']) { try { list.push([f + suffix, O.save(f)]); } catch (e) { list.push([f + suffix, null]); } } return list; };
		const first = saveAll('');
		let hash = 7;
		for (const c of commands) { const m = O.run(c[0], c.slice(1)); if (m.startsWith('This is not')) errors.push(c.join(' ') + ': ' + m); hash = step(hash, code(O.state()) + (m ? 1 : 0)); }
		try { O.show(false, true, true, 1); O.paint(context, 900, 700, 0); O.show(true, true, true, 1); O.paint(context, 900, 700, 200); } catch (e) { paint = String(e); }
		const second = saveAll('-edited'), played = play(), edited = O.save('tg');
		for (let i = 0; i < 300 && O.state().includes('"undo":true'); i ++) O.run('undo', []);
		const undone = O.save('tg');
		const read = d => { const r = JSON.parse(O.open(d)); return r.error ? 'ERROR' : clean(r.summary); };
		const check = list => { for (const [f, d] of list) lines.push([f, !d ? 'ERROR' : f.startsWith('ly') ? String(code(clean(write(d).replace(/version "[^"]*"/g, '')))) : read(d)]); };
		check(first); lines.push(['edit', hash + ' ' + read(edited)], ['play-edited', played]); check(second); lines.push(['undo', read(undone)]);
		return { text: lines.map(l => name + '\t' + l.join('\t')).join('\n') + '\n', paint, errors };
	};
}}();`); }
const names = fs.readdirSync(files).sort((a, b) => a < b ? -1 : 1), texts = {}, waiting = [...names], began = Date.now(), refused = new Map(), times = []; let painted = 0;
await Promise.all(browsers.map(async browser => {
	for (let name; (name = waiting.shift());) {
		const start = Date.now();
		const r = await browser.run(`T(${JSON.stringify(name)})`);
		texts[name] = r.text; times.push([Date.now() - start, name]); if (r.paint) { painted ++; console.log(name, 'cannot be drawn:', r.paint); }
		for (const e of r.errors || []) refused.set(e, name);
	}
}));
fs.writeFileSync(result, names.map(name => texts[name]).join(''));
const errors = [...new Set(browsers.flatMap(b => b.errors))];
console.log(`${names.length} files, ${commands.length} commands, ${painted} drawing errors, ${errors.length} page errors, ${Math.round((Date.now() - began) / 1000)} s`);
console.log('slowest: ' + times.sort((a, b) => b[0] - a[0]).slice(0, 4).map(t => t[1] + ' ' + t[0] + ' ms').join(', '));
for (const [e, n] of [...refused].slice(0, 15)) console.log(n, e.slice(0, 200));
for (const e of errors.slice(0, 8)) console.log(e.slice(0, 300));
await Promise.all(browsers.map(b => b.stop()));
process.exit(0);
