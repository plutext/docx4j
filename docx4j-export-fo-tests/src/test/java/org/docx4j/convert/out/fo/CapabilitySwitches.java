/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.

    docx4j is licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

        http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

 */
package org.docx4j.convert.out.fo;

/**
 * The test switches of the capabilities docx4j-fo-renderer 2.12-docx4j.2 added, for tests outside this package: a test
 * of what docx4j writes without one (on Apache FOP, or an older renderer) switches it off, and a test of what it writes
 * with one switches it on, whichever renderer is on the classpath.  {@link #reset()} hands each back to the renderer.
 * Until 17.3.7 these tests ran on 2.12-docx4j.1 only, which has none of them, so a test written for the path without one
 * passed by the renderer's absence.
 */
public final class CapabilitySwitches {

	private CapabilitySwitches() {
	}

	/** {@link FopCapabilities.Capability#ANCHORED_DRAWING_BAND}: a positioned, wrapped drawing marked as a band the
	 *  renderer places as Word does, instead of docx4j's own band. */
	public static void anchoredBand(Boolean on) {
		WordLayoutFixups.anchoredBandForTest = on;
	}

	/** {@link FopCapabilities.Capability#OBSTACLE_KEEP_ON_PAGE}: a marked band placed from its paragraph names the
	 *  foot it is kept on, and a wide wrapped box at a paragraph offset is written as such a band. */
	public static void keepOnPage(Boolean on) {
		WordLayoutFixups.keepOnPageForTest = on;
	}

	/** {@link FopCapabilities.Capability#LINE_SEGMENTS}: a picture anchored in its paragraph, wrapped square on both
	 *  sides, written as an obstacle. */
	public static void lineSegments(Boolean on) {
		WordLayoutFixups.lineSegmentsForTest = on;
	}

	/** {@link FopCapabilities.Capability#REGION_WRAPPED_SHAPES}: a header's or footer's wrapped shape carries
	 *  {@code fox:wrap}. */
	public static void regionWrappedShapes(Boolean on) {
		WordLayoutFixups.regionWrappedShapesForTest = on;
	}

	/** {@link FopCapabilities.Capability#STATIC_CONTENT_WRAP}: a header's or footer's text frame set on the next
	 *  paragraph's line carries {@code fox:wrap}. */
	public static void staticContentWrap(Boolean on) {
		WordLayoutFixups.staticContentWrapForTest = on;
	}

	/** {@link FopCapabilities.Capability#REGION_SHAPE_OBSTACLES}: a header's or footer's wrapped shape in the body's
	 *  area carries {@code fox:wrap}. */
	public static void regionShapeObstacles(Boolean on) {
		WordLayoutFixups.regionShapeObstaclesForTest = on;
	}

	/** {@link FopCapabilities.Capability#MARGIN_Y}: a drawing placed against the margin is placed against the body as
	 *  laid out. */
	public static void marginY(Boolean on) {
		WordLayoutFixups.marginYForTest = on;
	}

	/** {@link FopCapabilities.Capability#FIXED_TAB_BESIDE_OBSTACLE}: a leading tab's fixed leader is marked, so that the
	 *  renderer measures it from the margin beside an obstacle. */
	public static void fixedTabBesideObstacle(Boolean on) {
		XsltFOFunctions.fixedTabBesideObstacleForTest = on;
	}

	/** {@link FopCapabilities.Capability#TEXT_EFFECTS}: a run's text effects painted through the renderer. */
	public static void textEffects(Boolean on) {
		TextEffectsFo.enabledForTest = on;
	}

	/** Whether docx4j writes its docx4j: marks at all: only where the renderer carries Word layout (on Apache FOP it
	 *  writes none, CR-071 D7, {@link WordLayoutOn}), so a test of a mark one of these paths writes checks it only then. */
	public static boolean marksWritten() {
		return FopCapabilities.has(FopCapabilities.Capability.WORD_LAYOUT);
	}

	/** Each of them off: what docx4j writes for a renderer without them. */
	public static void noneOfThem() {
		anchoredBand(false);
		keepOnPage(false);
		lineSegments(false);
		regionWrappedShapes(false);
		staticContentWrap(false);
		marginY(false);
		fixedTabBesideObstacle(false);
		textEffects(false);
	}

	/** Each handed back to the renderer on the classpath. */
	public static void reset() {
		anchoredBand(null);
		keepOnPage(null);
		lineSegments(null);
		regionWrappedShapes(null);
		staticContentWrap(null);
		marginY(null);
		fixedTabBesideObstacle(null);
		textEffects(null);
	}
}
