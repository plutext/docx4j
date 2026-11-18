/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
 *  It imports ChristopherVR/ooxml (Apache-2.0) from a clone at run time; none of its code is copied here.
 */
// Runs ChristopherVR/ooxml's three SmartArt layout paths, as they are, on pptx files whose drawing part was removed,
// and writes each path's shapes (px at 96/in, relative to the graphic frame) as JSON.
// usage: tsx run_paths.ts <ooxml src/core> <stripped dir> <out.json>
import { readFileSync, readdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
const [C, DIR, OUT, CACHES] = process.argv.slice(2);
const FRAMES: Record<string, number[]> = CACHES ? Object.fromEntries(Object.entries(JSON.parse(readFileSync(CACHES, 'utf-8'))).map(([k, v]: any) => [k, v.frame])) : {};
const { PptxHandler } = await import(C + '/pptx/core/PptxHandler.ts');
const { runEngineLayout } = await import(C + '/diagram/engine/engine-to-result.ts');
const { interpretedLayoutToElements } = await import(C + '/pptx/core/utils/smartart-interpreter-drawing-bridge.ts');
const { interpretSmartArtLayout } = await import(C + '/pptx/core/utils/smartart-layout-interpreter.ts');
const { flattenNodes } = await import(C + '/diagram/layout/smartart-layout-style-helpers.ts');
const { computeSmartArtElementsWithoutCache } = await import(C + '/pptx/core/utils/smartart-decompose.ts');
const { ENGINE_FIRST_LAYOUT_IDS } = await import(C + '/diagram/engine/engine-first-allowlist.ts');

const PALETTE = ['#4472C4', '#ED7D31', '#A5A5A5', '#FFC000', '#5B9BD5', '#70AD47'];
function shapes(els: any[] | undefined, b: any) {
	if (!els) return null;
	const out: any[] = [];
	const walk = (e: any, dx: number, dy: number) => {
		if (e.type === 'group' && Array.isArray(e.children)) { for (const c of e.children) walk(c, dx, dy); return; }
		const text = (e.text ?? e.textSegments?.map((s: any) => s.text).join('') ?? '');
		out.push({
			type: e.type, geom: e.shapeType ?? (e.type === 'connector' ? 'connector' : e.type),
			x: e.x - b.x + dx, y: e.y - b.y + dy, w: e.width, h: e.height, rot: e.rotation ?? 0,
			flipH: !!e.flipHorizontal, flipV: !!e.flipVertical,
			text, fontPx: e.textStyle?.fontSize ?? e.textSegments?.[0]?.style?.fontSize ?? null,
			fill: e.shapeStyle?.fillColor ?? null, stroke: e.shapeStyle?.strokeColor ?? null,
		});
	};
	for (const e of els) walk(e, 0, 0);
	return out;
}
function attempt(f: () => any[] | undefined) {
	try { const r = f(); return r && r.length > 0 ? { ok: true, els: r } : { ok: false, why: 'declined' }; }
	catch (e: any) { return { ok: false, why: 'threw: ' + String(e?.message ?? e).slice(0, 200) }; }
}
const result: Record<string, any> = {};
for (const f of readdirSync(DIR).filter((n) => n.endsWith('.pptx')).sort()) {
	const buf = readFileSync(path.join(DIR, f));
	const { slides } = await new PptxHandler().load(buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength));
	const el: any = slides.flatMap((s: any) => s.elements).find((e: any) => e.type === 'smartArt');
	const d = el?.smartArtData;
	if (!d) { result[f] = { error: 'no smartArt element' }; continue; }
	const b = { x: el.x, y: el.y, width: el.width, height: el.height };
	const nodes = d.nodes ?? [];
	const palette = d.colorTransform?.fillColors?.length ? d.colorTransform.fillColors : PALETTE;
	const style = d.style ?? 'flat';
	const bullet = d.presLayoutVars?.bulletEnabled;
	const bridge = (r: any) => r && r.nodes?.length ? interpretedLayoutToElements(r, nodes, b, bullet, d.connections) : undefined;
	let raw: any = undefined;
	const engine = attempt(() => { raw = runEngineLayout(d, b, nodes, palette, style); return bridge(raw); });
	// the engine's own floats: the bridge writes one element a result node, in order, rounding each to a whole px
	let engineRaw: any = { ok: false, why: 'no engine result' };
	if (engine.ok && raw && raw.nodes.length === engine.els.length) {
		const els = engine.els.map((e: any, i: number) => {
			const n = raw.nodes[i];
			let x, y, w, h;
			if (n.kind === 'rect') { x = n.x; y = n.y; w = n.width; h = n.height; }
			else if (n.kind === 'circle') { const hw = n.rx ?? n.r, hh = n.ry ?? n.r; x = n.cx - hw; y = n.cy - hh; w = 2 * hw; h = 2 * hh; }
			else { const xs = n.points.map((q: any) => q.x), ys = n.points.map((q: any) => q.y); x = Math.min(...xs); y = Math.min(...ys); w = Math.max(...xs) - x; h = Math.max(...ys) - y; }
			return { ...e, x: b.x + x, y: b.y + y, width: w, height: h };
		});
		engineRaw = { ok: true, els };
	} else if (engine.ok) engineRaw = { ok: false, why: 'node/element counts differ' };
	// the engine's floats in the frame's exact extent (their loader rounds the frame to whole px)
	let engineExact: any = { ok: false, why: 'no frame given' };
	const fe = FRAMES[f];
	if (fe) {
		const bx = { x: fe[0] / 9525, y: fe[1] / 9525, width: fe[2] / 9525, height: fe[3] / 9525 };
		try {
			const rx = runEngineLayout(d, bx, nodes, palette, style);
			const ex = rx && rx.nodes.length ? interpretedLayoutToElements(rx, nodes, bx, bullet, d.connections) : undefined;
			if (ex && ex.length === rx.nodes.length) {
				engineExact = { ok: true, els: ex.map((e: any, i: number) => {
					const n = rx.nodes[i];
					let x, y, w, h;
					if (n.kind === 'rect') { x = n.x; y = n.y; w = n.width; h = n.height; }
					else if (n.kind === 'circle') { const hw = n.rx ?? n.r, hh = n.ry ?? n.r; x = n.cx - hw; y = n.cy - hh; w = 2 * hw; h = 2 * hh; }
					else { const xs = n.points.map((q: any) => q.x), ys = n.points.map((q: any) => q.y); x = Math.min(...xs); y = Math.min(...ys); w = Math.max(...xs) - x; h = Math.max(...ys) - y; }
					// relative to the rounded frame, as every other path is written
					return { ...e, x: b.x + x, y: b.y + y, width: w, height: h };
				}) };
			} else engineExact = { ok: false, why: ex ? 'node/element counts differ' : 'declined' };
		} catch (e: any) { engineExact = { ok: false, why: 'threw: ' + String(e?.message ?? e).slice(0, 200) }; }
	}
	const legacy = attempt(() => d.layoutDefinition ? bridge(interpretSmartArtLayout({
		layoutDefinition: d.layoutDefinition, nodes, flat: flattenNodes(nodes),
		box: { width: b.width, height: b.height }, palette, style, elementId: 'm',
		...(d.presLayoutVars !== undefined && { presLayoutVars: d.presLayoutVars }),
		...(d.colorTransform?.roleColors !== undefined && { colorRoles: d.colorTransform.roleColors }),
		...(d.connections !== undefined && { connections: d.connections }),
		...(d.themeMinorFont !== undefined && { fontName: d.themeMinorFont }),
	})) : undefined);
	const heuristic = attempt(() => computeSmartArtElementsWithoutCache({ ...d, layoutDefinition: undefined, drawingShapes: undefined }, b));
	const chain = attempt(() => computeSmartArtElementsWithoutCache({ ...d, drawingShapes: undefined }, b));
	const uid = d.layoutDefinition?.uniqueId;
	result[f] = {
		frame: [b.x, b.y, b.width, b.height], uniqueId: uid, engineFirst: !!(uid && ENGINE_FIRST_LAYOUT_IDS.has(uid)),
		hadDrawing: !!(d.drawingShapes && d.drawingShapes.length),
		nodes: nodes.length,
		paths: Object.fromEntries(Object.entries({ engine, engineRaw, engineExact, legacy, heuristic, chain }).map(([k, v]: any) =>
			[k, v.ok ? { ok: true, shapes: shapes(v.els, b) } : { ok: false, why: v.why }])),
	};
}
writeFileSync(OUT, JSON.stringify(result));
console.log(Object.keys(result).length, 'files');
