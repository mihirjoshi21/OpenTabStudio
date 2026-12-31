// The smallest page which uses opentabstudio.js: opens a song, draws it, and saves it in another format
main();	// adds its functions to window.OpenTabStudio
const get = id => document.getElementById(id);
get('file').onchange = async event => {
	const result = JSON.parse(OpenTabStudio.open(new Int8Array(await event.target.files[0].arrayBuffer())));
	get('text').textContent = result.error || result.summary;
	get('save').disabled = !!result.error;
	if (result.error) return;
	OpenTabStudio.show(false, true, true, 1);	// one track, score, tablature, size
	OpenTabStudio.paint(get('canvas').getContext('2d'), 1000, 700, 0);
};
get('save').onclick = () => {
	const link = document.createElement('a');
	link.href = URL.createObjectURL(new Blob([OpenTabStudio.save('gp5')])); link.download = 'song.gp5'; link.click();
};
