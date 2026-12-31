#!/usr/bin/env python3
"""Generates icons for high resolution screens: share/skins/<skin>/2x/<icon>.png, from the same SVG files as build_skin.sh.
usage: build_hidpi.py <path of Chrome or Chromium> [skin...]
Icons which are not the same as the ones in low resolution are not written: application uses the normal ones instead."""
import base64, gzip, json, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.realpath(__file__))
SKINS = os.path.join(HERE, '..', 'share', 'skins')
MAX_DIFFERENCE = 26

PAGE = '''<!DOCTYPE html><meta charset="utf-8"><pre id="out"></pre><script>
const ICONS = %s;
function load(url) { return new Promise((ok, ko) => { const i = new Image(); i.onload = () => ok(i); i.onerror = ko; i.src = url; }); }
function canvas(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; }
(async () => {
  const result = {};
  for (const icon of ICONS) {
    try {
      const reference = await load(icon.reference), w = reference.width, h = reference.height;
      const image = await load(icon.svg), big = canvas(2 * w, 2 * h), context = big.getContext('2d');
      context.drawImage(image, 2 * icon.margin, 2 * icon.margin, 2 * (w - 2 * icon.margin), 2 * (h - 2 * icon.margin));
      const data = context.getImageData(0, 0, 2 * w, 2 * h);
      for (let i = 0; i < data.data.length; i++) {
        if (i %% 4 == 3) data.data[i] *= icon.opacity;
        else if (icon.grey) { if (i %% 4 == 0) { const g = (data.data[i] + data.data[i + 1] + data.data[i + 2]) / 3; data.data[i] = data.data[i + 1] = data.data[i + 2] = g; } }
        else data.data[i] = Math.min(255, Math.max(0, data.data[i] + icon.light));
      }
      context.putImageData(data, 0, 0);
      const small = canvas(w, h), sc = small.getContext('2d'); sc.imageSmoothingQuality = 'high'; sc.drawImage(big, 0, 0, w, h);
      const rc = canvas(w, h).getContext('2d'); rc.drawImage(reference, 0, 0);
      const a = sc.getImageData(0, 0, w, h).data, b = rc.getImageData(0, 0, w, h).data;
      let difference = 0, weight = 1;
      for (let i = 0; i < a.length; i += 4) {
        weight += Math.max(a[i + 3], b[i + 3]) / 255;
        for (let c = 0; c < 4; c++) difference += Math.abs(c == 3 ? a[i + 3] - b[i + 3] : (a[i + c] * a[i + 3] - b[i + c] * b[i + 3]) / 255) / 4;
      }
      result[icon.name] = {difference: difference / weight, small: small.toDataURL(), png: big.toDataURL()};
    } catch (e) { result[icon.name] = {error: String(e)}; }
  }
  document.getElementById('out').textContent = 'RESULT' + JSON.stringify(result) + 'END';
})();
</script>'''


def data_url(content, kind):
	return 'data:image/%s;base64,%s' % (kind, base64.b64encode(content).decode())


def read_svg(path):
	content = open(path, 'rb').read()
	return (gzip.decompress(content) if content[:2] == b'\x1f\x8b' else content).decode('utf-8')


def script_icons(folder):
	"""content of the ICONS table of build_skin.sh"""
	text = open(os.path.join(folder, 'build_skin.sh')).read()
	variables = dict(re.findall(r'(?m)^(\w+)="?([^\s"#]*#?[^\s"#]*)"?', text))
	expand = lambda value: re.sub(r'\$\{?(\w+)\}?', lambda m: variables.get(m.group(1), m.group(0)), value)
	light = [int(variables[key].rstrip('%')) * 255 // 100 for key in ('C_N_HI', 'C_D_HI')]
	for source, targets in re.findall(r'(?m)^\s*\["([^"]+)"\]="([^"]+)"', text):
		for target in targets.split():
			match = re.match(r'(\d+)x(\d+)(?:\+(\d+))?(-H)?:(.+)$', expand(target))
			if match and source.endswith('.svg'):
				yield expand(source), match.group(5), int(match.group(3) or 0), (light if match.group(4) else [0, 0])


def breeze(folder, dark):
	for source, name, margin, light in script_icons(folder):
		svg = read_svg(os.path.join(folder, source))
		yield name, (svg.replace('#232629', '#eff0f1') if dark else svg), margin, light[dark]


def symbolic(folder, dark):
	css = open(os.path.join(folder, 'build_style_dark.css' if dark else 'build_style.css')).read()
	for source, name, margin, light in script_icons(folder):
		svg = read_svg(os.path.join(folder, source))
		yield name, re.sub(r'(<svg\b[^>]*>)', lambda m: m.group(1) + '<style>' + css + '</style>', svg, count=1), margin, light[dark]


def oxygen(folder, dark):
	skin = os.path.join(folder, 'Oxygen-dark' if dark else 'Oxygen')
	gradient_file = os.path.join(skin, 'other', 'Breeze_Gradient.svg')
	for size in sorted(os.listdir(skin)):
		if not re.match(r'\d+x\d+$', size):
			continue
		for file in sorted(os.listdir(os.path.join(skin, size))):
			name, extension = os.path.splitext(file)
			if extension not in ('.svg', '.svgz'):
				continue
			svg, light, script = read_svg(os.path.join(skin, size, file)), 0, os.path.join(skin, size, name + '.sh')
			if os.path.exists(script):
				commands = open(script).read()
				add = re.search(r'gm convert -operator all add (-?\d+)% - \$out_icon\s*$', commands)
				if 'composite' in commands or (not add and 'Breeze_Gradient' not in commands):
					continue	# several images, not supported here
				light = (int(add.group(1)) * 255 // 100 if add else 0)
				if 'Breeze_Gradient' in commands:
					definitions = '\n'.join(re.findall(r'(?s)<linearGradient.*?</linearGradient>', open(gradient_file).read()))
					definitions = re.sub(r'\s(?!xlink:href)[\w-]+:[\w-]+="[^"]*"', '', definitions).replace('xlink:href', 'href')	# editor data
					svg = re.sub(r'(<svg\b[^>]*>)', lambda m: m.group(1) + '<defs>' + definitions + '</defs>', svg.replace('fill="#232629"', 'fill="url(#Gradient1)"'), count=1)
			yield name + '.png', svg, 0, light


def sized(svg):
	"""a picture without size is not displayed"""
	tag = re.search(r'<svg\b[^>]*>', svg).group(0)
	if not re.search(r'\bviewBox=', tag):
		width, height = (re.search(r'\b%s="([\d.]+)' % key, tag).group(1) for key in ('width', 'height'))
		tag2 = tag[:-1] + ' viewBox="0 0 %s %s">' % (width, height)
	else:
		tag2 = tag
	tag2 = re.sub(r'\s(width|height)="[^"]*"', '', tag2)
	return svg.replace(tag, tag2[:4] + ' width="256" height="256"' + tag2[4:], 1)


def main(browser, names):
	for name, reader in (('Breeze', breeze), ('Symbolic', symbolic), ('Oxygen', oxygen)):
		for dark in (0, 1):
			skin = name + ('-dark' if dark else '')
			if names and skin not in names:
				continue
			icons = []
			for icon, svg, margin, light in reader(os.path.join(HERE, name), dark):
				reference = os.path.join(SKINS, skin, icon)
				if os.path.exists(reference):
					inactive = (name == 'Oxygen' and re.match(r'(solo|mute)-disabled', icon))
					icons.append({'name': icon, 'svg': data_url(sized(svg).encode(), 'svg+xml'), 'reference': data_url(open(reference, 'rb').read(), 'png'),
						'margin': margin, 'light': (0 if inactive else light), 'opacity': (0.45 if inactive else 1), 'grey': bool(inactive), 'replace': bool(inactive)})
			with tempfile.TemporaryDirectory() as folder:
				page = os.path.join(folder, 'page.html')
				open(page, 'w').write(PAGE % json.dumps(icons))
				output = subprocess.run([browser, '--headless', '--disable-gpu', '--no-first-run', '--user-data-dir=' + folder + '/profile', '--virtual-time-budget=60000', '--dump-dom', 'file://' + page],
					stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=300).stdout.decode()
			result = json.loads(re.search(r'RESULT(.*?)END</pre>', output, re.S).group(1).replace('&lt;', '<').replace('&gt;', '>').replace('&amp;', '&'))
			target = os.path.join(SKINS, skin, '2x')
			os.makedirs(target, exist_ok=True)
			replaced = {icon['name'] for icon in icons if icon['replace']}
			written = 0
			for icon, item in sorted(result.items()):
				if 'error' in item or (item['difference'] > MAX_DIFFERENCE and icon not in replaced):
					print('  %s: not written, %s' % (icon, item.get('error') or 'difference %.1f' % item['difference']))
					continue
				open(os.path.join(target, icon), 'wb').write(base64.b64decode(item['png'].split(',')[1]))
				if icon in replaced:
					open(os.path.join(SKINS, skin, icon), 'wb').write(base64.b64decode(item['small'].split(',')[1]))
				written += 1
			total = len([file for file in os.listdir(os.path.join(SKINS, skin)) if file.endswith('.png')])
			print('%s: %d icons of %d' % (skin, written, total))


main(sys.argv[1], sys.argv[2:])
