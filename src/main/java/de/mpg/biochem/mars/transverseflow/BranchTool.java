/*-
 * #%L
 * Mars command and definitions for transverse flow molecule types.
 * %%
 * Copyright (C) 2023 - 2026 Karl Duderstadt
 * %%
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */

package de.mpg.biochem.mars.transverseflow;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntSupplier;

import de.mpg.biochem.mars.fx.bdv.fx.ViewerMouseTool;
import de.mpg.biochem.mars.fx.bdv.fx.ViewerOverlay;
import de.mpg.biochem.mars.fx.bdv.fx.image.MarsImagePane;
import de.mpg.biochem.mars.image.DNASegment;
import javafx.scene.canvas.GraphicsContext;

/**
 * Draws one branch for each timepoint: click where it starts on the arch, then
 * its end. Drawing again in a timepoint replaces the branch.
 */
class BranchTool implements ViewerOverlay, ViewerMouseTool {

	private final Map<Integer, DNASegment> branches = new HashMap<>();
	private final IntSupplier timepoint;
	private final Runnable changed;
	// The branch that still follows the mouse, or null.
	private DNASegment unfinished;
	private int unfinishedT;

	BranchTool(final IntSupplier timepoint, final Runnable changed) {
		this.timepoint = timepoint;
		this.changed = changed;
	}

	/** The finished branches by timepoint. */
	Map<Integer, DNASegment> getBranches() {
		return new HashMap<>(branches);
	}

	/** Removes the branch in the timepoint shown, finished or not. */
	void removeCurrent() {
		unfinished = null;
		branches.remove(timepoint.getAsInt());
		changed.run();
	}

	void clear() {
		unfinished = null;
		branches.clear();
		changed.run();
	}

	@Override
	public boolean pressed(final double x, final double y,
		final double tolerance)
	{
		final int t = timepoint.getAsInt();
		// Start again if the timepoint changed in between.
		if (unfinished == null || unfinishedT != t) {
			unfinished = new DNASegment(x, y, x, y);
			unfinishedT = t;
		}
		else {
			moved(x, y);
			branches.put(t, unfinished);
			unfinished = null;
		}
		changed.run();
		return true;
	}

	@Override
	public void moved(final double x, final double y) {
		if (unfinished == null) return;
		unfinished.setX2(x);
		unfinished.setY2(y);
		changed.run();
	}

	@Override
	public void draw(final GraphicsContext gc, final ViewPosition view) {
		final DNASegment branch = unfinished != null &&
			unfinishedT == view.timepoint ? unfinished : branches.get(
				view.timepoint);
		if (branch == null) return;
		gc.setStroke(MarsImagePane.OVERLAY_COLOR);
		gc.setLineWidth(3);
		ArchSection.strokeBranch(gc, view, branch);
	}
}
