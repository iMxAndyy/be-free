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

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

public class BeFreeConfigTest
{
	/**
	 * RuneLite reads settings through a generated class outside this package, so a setting whose type is
	 * not public crashes the whole client as soon as it is read.
	 */
	@Test
	public void everySettingCanBeReadTheWayRuneLiteReadsThem() throws Exception
	{
		InvocationHandler handler = (proxy, method, args) -> valueOf(method.getReturnType());
		BeFreeConfig config = (BeFreeConfig) Proxy.newProxyInstance(
			BeFreeConfig.class.getClassLoader(), new Class<?>[]{BeFreeConfig.class}, handler);
		int read = 0;
		for (Method setting : BeFreeConfig.class.getMethods())
		{
			if (setting.isAnnotationPresent(ConfigItem.class))
			{
				setting.invoke(config);
				read++;
			}
		}
		assertTrue(read > 0);
	}

	/** Never null for a type of the plugin's own: Java only checks access when there is a value. */
	private static Object valueOf(Class<?> type)
	{
		if (type.isEnum())
		{
			return type.getEnumConstants()[0];
		}
		return type == int.class ? (Object) 1 : type == boolean.class ? (Object) true : null;
	}
}
