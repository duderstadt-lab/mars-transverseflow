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

import java.awt.geom.Point2D;

import de.mpg.biochem.mars.fx.bdv.fx.ViewerMouseTool;
import de.mpg.biochem.mars.fx.bdv.fx.ViewerOverlay;
import de.mpg.biochem.mars.fx.bdv.fx.image.MarsImagePane;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws an arch: click both ends, then drag the ends and handles to fit the DNA.
 * Dragging anywhere else moves the image.
 */
class ArchTool implements ViewerOverlay, ViewerMouseTool {

	private static final double HANDLE_FACTOR = 0.25;
	private static final double RADIUS = 5;

	private final Runnable changed;
	// Top, bottom, top handle and bottom handle. Null before the first click.
	private Point2D.Double[] points;
	// The bottom still follows the mouse.
	private boolean unfinished = false;
	private Point2D.Double dragged;
	private double offsetX, offsetY;

	ArchTool(final Runnable changed) {
		this.changed = changed;
	}

	/** The arch, or null if it is not finished. */
	Arch getArch() {
		return points == null || unfinished ? null : new Arch(points[0], points[1],
			points[2], points[3]);
	}

	void clear() {
		points = null;
		dragged = null;
		unfinished = false;
		changed.run();
	}

	@Override
	public boolean pressed(final double x, final double y,
		final double tolerance)
	{
		dragged = null;
		if (points == null) {
			points = new Point2D.Double[4];
			for (int i = 0; i < points.length; i++)
				points[i] = new Point2D.Double(x, y);
			unfinished = true;
		}
		else if (unfinished) {
			moved(x, y);
			// Not for a double click.
			unfinished = points[0].distance(points[1]) <= tolerance;
		}
		else {
			double nearest = tolerance;
			for (Point2D.Double point : points) {
				final double distance = point.distance(x, y);
				if (distance >= nearest) continue;
				nearest = distance;
				dragged = point;
			}
			if (dragged == null) return false;
			offsetX = dragged.x - x;
			offsetY = dragged.y - y;
		}
		changed.run();
		return true;
	}

	@Override
	public void dragged(final double x, final double y) {
		if (dragged == null) return;
		dragged.setLocation(x + offsetX, y + offsetY);
		changed.run();
	}

	@Override
	public void moved(final double x, final double y) {
		if (!unfinished) return;
		points[1].setLocation(x, y);
		// Handles to the side of the line between the ends.
		final double dx = (x - points[0].x) * HANDLE_FACTOR;
		final double dy = (y - points[0].y) * HANDLE_FACTOR;
		points[2].setLocation(points[0].x + dx - dy, points[0].y + dy + dx);
		points[3].setLocation(x - dx - dy, y - dy + dx);
		changed.run();
	}

	@Override
	public void draw(final GraphicsContext gc, final ViewPosition view) {
		if (points == null) return;
		gc.setStroke(MarsImagePane.OVERLAY_COLOR);
		gc.setLineWidth(3);
		ArchSection.strokeArch(gc, view, new Arch(points[0], points[1], points[2],
			points[3]));
		gc.setStroke(Color.GRAY);
		gc.setLineWidth(1);
		for (int i = 0; i < 2; i++)
			gc.strokeLine(view.x(points[i].x, points[i].y), view.y(points[i].x,
				points[i].y), view.x(points[i + 2].x, points[i + 2].y), view.y(
					points[i + 2].x, points[i + 2].y));
		for (int i = 0; i < 4; i++) {
			gc.setFill(i < 2 ? Color.LIGHTGRAY : Color.GRAY);
			ArchSection.fillPoint(gc, view, points[i], RADIUS);
		}
	}
}
