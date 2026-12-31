// starts Chrome without a window, and a small web server. Only uses Node.js
import http from 'http'; import fs from 'fs'; import os from 'os'; import path from 'path'; import { spawn } from 'child_process';

const TYPES = { html: 'text/html', js: 'text/javascript', mjs: 'text/javascript', css: 'text/css', svg: 'image/svg+xml', json: 'application/json', webmanifest: 'application/manifest+json', png: 'image/png', txt: 'text/plain' };

export async function start(site, { files = '', size = [1280, 860], port = 0 } = {}) {
	const requests = [];
	const server = http.createServer((request, response) => {
		const name = decodeURIComponent(request.url.split('?')[0]);
		requests.push(name);
		const file = name.startsWith('/files/') ? path.join(files, name.slice(7)) : path.join(site, name.endsWith('/') ? name + 'index.html' : name);
		fs.readFile(file, (error, data) => {
			if (error) { response.writeHead(404); response.end(); return; }
			response.writeHead(200, { 'content-type': TYPES[file.split('.').pop()] || 'application/octet-stream' });
			response.end(data);
		});
	});
	await new Promise(done => server.listen(port, '127.0.0.1', done));
	const url = `http://127.0.0.1:${server.address().port}/`;
	const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'opentabstudio-'));
	const program = process.env.CHROME || (process.platform === 'darwin' ? '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome' : 'google-chrome');
	const chrome = spawn(program, ['--headless', '--remote-debugging-port=0', '--user-data-dir=' + profile, `--window-size=${size}`, '--no-first-run', '--mute-audio', '--autoplay-policy=no-user-gesture-required', 'about:blank']);
	const address = await new Promise((done, fail) => {
		let text = ''; chrome.on('error', fail);
		chrome.stderr.on('data', data => { text += data; const found = text.match(/ws:\/\/[^/]+/); if (found) done(found[0].slice(5)); });
	});
	const target = (await (await fetch(`http://${address}/json`)).json()).find(t => t.type === 'page');
	const socket = new WebSocket(target.webSocketDebuggerUrl);
	await new Promise(done => socket.onopen = done);
	let id = 0; const waiting = new Map(), errors = [];
	socket.onmessage = event => {
		const message = JSON.parse(event.data);
		if (message.id) { waiting.get(message.id)(message); waiting.delete(message.id); }
		else if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails.exception?.description || message.params.exceptionDetails.text);
		else if (message.method === 'Runtime.consoleAPICalled' && message.params.type === 'error') errors.push(message.params.args.map(a => a.value || a.description).join(' '));
	};
	const send = (method, params = {}) => new Promise(done => { waiting.set(++id, done); socket.send(JSON.stringify({ id, method, params })); });
	const run = async expression => {
		const { result, error } = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true, userGesture: true });
		if (error || result.exceptionDetails) throw new Error((error?.message || result.exceptionDetails.exception?.description || result.exceptionDetails.text) + '\n in ' + expression.slice(0, 200));
		return result.result.value;
	};
	const wait = async (expression, limit = 15000) => {
		for (const end = Date.now() + limit; Date.now() < end; await new Promise(done => setTimeout(done, 30))) if (await run(expression)) return;
		throw new Error('waited too long for ' + expression + '\n' + errors.join('\n'));
	};
	await send('Page.enable'); await send('Runtime.enable'); await send('Network.enable');
	return {
		url, server, requests, errors, send, run, wait,
		sleep: time => new Promise(done => setTimeout(done, time)),
		open: async (query = '') => { await send('Page.navigate', { url: url + query }); await wait('document.readyState === "complete" && !!window.OpenTabStudio'); },
		picture: async file => fs.writeFileSync(file, Buffer.from((await send('Page.captureScreenshot', { format: 'png' })).result.data, 'base64')),
		stop: async () => {
			socket.close(); const closed = new Promise(done => chrome.once('exit', done)); chrome.kill(); await closed; server.close(); server.closeAllConnections();
			fs.rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
		},
	};
}
