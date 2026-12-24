/*
 * Copyright (c) 2026, iMxAndyy
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.befree;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** What the different sorts of creature have in common, and where they differ. */
@Getter
@AllArgsConstructor
enum Kind
{
	LIZARD("Hsss!", "Traps dodged", 1, Integer.MAX_VALUE, 25, 3),
	/** These hover about two tiles up, and their models have a speck on the ground to say where that is. */
	BUTTERFLY("Not again!", "Nets dodged", 4, -100, 50, 11),
	/** These crept into a bucket by themselves, so they have no trap to remember. */
	LETVEK(null, null, 1, Integer.MAX_VALUE, 25, 3),
	/** Nobody ever set a trap for one. */
	TOY(null, null, 1, Integer.MAX_VALUE, 15, 3);

	/** What it says when it remembers how it was caught. */
	private final String cry;
	private final String dodgedLabel;

	/** How many times shorter it rests than a lizard. */
	private final int restlessness;

	/** The lowest part of the model its picture shows, where up is negative, and how far above it is seen from. */
	private final int pictureFloor;
	private final int picturePitch;

	/** How many tiles across to look around it for the mouse. */
	private final int mouseTiles;
}
