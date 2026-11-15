import java.io.File;
import java.io.PrintWriter;
import java.util.*;
import java.util.regex.*;

import org.docx4j.XmlUtils;
import org.docx4j.dml.*;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram2008.*;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.DrawingML.*;

/** CR-082 phase 0 breadth survey: every SmartArt's drawing cache read through the typed DiagramDrawingPart,
 *  its features counted, and the data model's text checked against the cache's (D4's stale-cache check, as a
 *  completeness test).  One TSV line a file.  args: out.tsv files-or-dirs... */
public class SmartArtSurvey {

	static final Pattern REL_ID = Pattern.compile("dataModelExt\\b[^>]*\\brelId=\"([^\"]+)\"");

	static class Counts {
		int sp, grpSp, cxn, custGeom, txBody, txXfrm, txXfrmRot, spRot, flip, blip, effects, sp3d, scene3d, runs, bodyRot,
				vert, autofit, bullets, lnRef;
		Map<String, Integer> prst = new TreeMap<>();
		Set<String> cacheText = new HashSet<>();
		Set<String> modelIds = new HashSet<>();
	}

	static void walk(CTGroupShape g, Counts c) {
		for (Object o : g.getSpOrGrpSp()) {
			if (o instanceof CTGroupShape) { c.grpSp++; walk((CTGroupShape) o, c); continue; }
			if (!(o instanceof CTShape)) continue;
			CTShape s = (CTShape) o;
			c.sp++;
			if (s.getModelId() != null) c.modelIds.add(s.getModelId());
			CTShapeProperties pr = s.getSpPr();
			if (pr != null) {
				if (pr.getPrstGeom() != null) c.prst.merge(pr.getPrstGeom().getPrst().value(), 1, Integer::sum);
				if (pr.getCustGeom() != null) c.custGeom++;
				if (pr.getXfrm() != null) {
					if (pr.getXfrm().getRot() != 0) c.spRot++;
					if (pr.getXfrm().isFlipH() || pr.getXfrm().isFlipV()) c.flip++;
				}
				if (pr.getBlipFill() != null) c.blip++;
				if (pr.getEffectLst() != null && (pr.getEffectLst().getOuterShdw() != null || pr.getEffectLst().getGlow() != null
						|| pr.getEffectLst().getInnerShdw() != null || pr.getEffectLst().getSoftEdge() != null
						|| pr.getEffectLst().getReflection() != null || pr.getEffectLst().getPrstShdw() != null)) c.effects++;
				if (pr.getSp3D() != null) c.sp3d++;
				if (pr.getScene3D() != null) c.scene3d++;
			}
			if (s.getStyle() != null && s.getStyle().getLnRef() != null) c.lnRef++;
			if (s.getTxXfrm() != null) { c.txXfrm++; if (s.getTxXfrm().getRot() != 0) c.txXfrmRot++; }
			CTTextBody tb = s.getTxBody();
			if (tb != null) {
				c.txBody++;
				CTTextBodyProperties bp = tb.getBodyPr();
				if (bp != null) {
					if (bp.getRot() != null && bp.getRot() != 0) c.bodyRot++;
					if (bp.getVert() != null && bp.getVert() != STTextVerticalType.HORZ) c.vert++;
					if (bp.getNormAutofit() != null) c.autofit++;
				}
				for (CTTextParagraph p : tb.getP()) {
					if (p.getPPr() != null && p.getPPr().getBuChar() != null) c.bullets++;
					StringBuilder sb = new StringBuilder();
					for (Object r : p.getEGTextRun()) {
						if (r instanceof CTRegularTextRun) { c.runs++; sb.append(((CTRegularTextRun) r).getT()); }
					}
					String t = sb.toString().trim();
					if (!t.isEmpty()) c.cacheText.add(t);
				}
			}
		}
	}

	static Set<String> modelText(CTDataModel dm) {
		Set<String> out = new HashSet<>();
		for (CTPt pt : dm.getPtLst().getPt()) {
			String type = pt.getType() == null ? "node" : pt.getType().value();
			if (!type.equals("node") && !type.equals("asst")) continue;
			if (pt.getT() == null) continue;
			for (CTTextParagraph p : pt.getT().getP()) {
				StringBuilder sb = new StringBuilder();
				for (Object r : p.getEGTextRun()) if (r instanceof CTRegularTextRun) sb.append(((CTRegularTextRun) r).getT());
				String t = sb.toString().trim();
				if (!t.isEmpty()) out.add(t);
			}
		}
		return out;
	}

	public static void main(String[] args) throws Exception {
		List<File> files = new ArrayList<>();
		for (int i = 1; i < args.length; i++) {
			File f = new File(args[i]);
			if (f.isDirectory()) { File[] l = f.listFiles((d, n) -> n.endsWith(".docx")); Arrays.sort(l); files.addAll(Arrays.asList(l)); }
			else files.add(f);
		}
		try (PrintWriter out = new PrintWriter(args[0], "UTF-8")) {
			out.println("file\tstatus\tdiagrams\tsp\tgrpSp\tcxnSp\tprst\tcustGeom\ttxBody\ttxXfrm\ttxXfrmRot\tspRot\tflip\tblipFill\teffects\tsp3d\tscene3d\tbodyRot\tvert\tnormAutofit\tbuChar\truns\tmodelText\tcacheText\tmissingText\tmodelIdsInCache");
			for (File f : files) {
				String status = "ok";
				Counts c = new Counts();
				int diagrams = 0, modelN = 0, missing = 0, idsInCache = 0;
				List<String> miss = new ArrayList<>();
				try {
					WordprocessingMLPackage pkg = WordprocessingMLPackage.load(f);
					for (Part p : pkg.getParts().getParts().values()) {
						if (!(p instanceof DiagramDataPart)) continue;
						diagrams++;
						CTDataModel dm = ((DiagramDataPart) p).getJaxbElement();
						Matcher m = REL_ID.matcher(XmlUtils.marshaltoString(dm, true, false));
						if (!m.find()) { status = "no-dataModelExt"; continue; }
						// the host part: here always the main document; a header's diagram is reported, not followed
						Part d = pkg.getMainDocumentPart().getRelationshipsPart().getPart(m.group(1));
						if (!(d instanceof DiagramDrawingPart)) { status = "relId-not-drawing:" + (d == null ? "null" : d.getClass().getSimpleName()); continue; }
						CTDrawing dr = ((DiagramDrawingPart) d).getJaxbElement();   // the D2 fix
						Counts dc = new Counts();
						walk(dr.getSpTree(), dc);
						Set<String> mt = modelText(dm);
						modelN += mt.size();
						for (String t : mt) if (!dc.cacheText.contains(t)) { missing++; miss.add(t); }
						for (CTPt pt : dm.getPtLst().getPt()) if (dc.modelIds.contains(pt.getModelId())) idsInCache++;
						// cxnSp aren't in the JAXB model's getSpOrGrpSp: count from the XML
						String xml = XmlUtils.marshaltoString(dr, true, false);
						Matcher cm = Pattern.compile("<dsp:cxnSp\\b").matcher(xml);
						while (cm.find()) c.cxn++;
						merge(c, dc);
					}
				} catch (Throwable t) {
					status = t.getClass().getSimpleName() + ":" + String.valueOf(t.getMessage()).replaceAll("[\t\n\r]", " ");
					if (status.length() > 160) status = status.substring(0, 160);
				}
				out.println(String.join("\t", f.getName(), status, "" + diagrams, "" + c.sp, "" + c.grpSp, "" + c.cxn,
						c.prst.toString().replace(" ", ""), "" + c.custGeom, "" + c.txBody, "" + c.txXfrm, "" + c.txXfrmRot,
						"" + c.spRot, "" + c.flip, "" + c.blip, "" + c.effects, "" + c.sp3d, "" + c.scene3d, "" + c.bodyRot,
						"" + c.vert, "" + c.autofit, "" + c.bullets, "" + c.runs, "" + modelN, "" + c.cacheText.size(),
						"" + missing + (miss.isEmpty() ? "" : " " + miss.toString().replaceAll("[\t\n\r]", " ")), "" + idsInCache));
			}
		}
	}

	static void merge(Counts a, Counts b) {
		a.sp += b.sp; a.grpSp += b.grpSp; a.custGeom += b.custGeom; a.txBody += b.txBody; a.txXfrm += b.txXfrm;
		a.txXfrmRot += b.txXfrmRot; a.spRot += b.spRot; a.flip += b.flip; a.blip += b.blip; a.effects += b.effects;
		a.sp3d += b.sp3d; a.scene3d += b.scene3d; a.runs += b.runs; a.bodyRot += b.bodyRot; a.vert += b.vert;
		a.autofit += b.autofit; a.bullets += b.bullets;
		for (Map.Entry<String, Integer> e : b.prst.entrySet()) a.prst.merge(e.getKey(), e.getValue(), Integer::sum);
		a.cacheText.addAll(b.cacheText);
	}
}
