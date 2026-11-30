/**
 * Copyright 2017-2026 Jan Lolling jan.lolling@gmail.com
 * 
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.cimt.talendcomp.dev.test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import de.cimt.talendcomp.dev.ComponentUtil;

public class TestComponentUtil {
	
	@Test
	public void testReadAndWrite() throws Exception {
		ComponentUtil util = new ComponentUtil();
		util.addJarFile("src/test/resources/jlo-talendcomp-json-13.2.jar", "de.jlo.talendcomp", "jlo-talendcomp-json", "13.2");
		util.setComponentBaseDir("src/test/components/");
		util.setComponentName("tTest");
		util.setComponentVersion("1.0");
		util.setUseTalendLibrariesMavenLocation(false);
		util.readXmlConfiguration();
		util.clearComponentJars();
		util.copyJars();
		util.setupXMLImports(false, null);
		util.setupXMLReleaseLabel();
		util.writeXmlConfiguration();
		util.checkMissingMessageProperties();
		if (util.getListMissingMessageProperties().size() > 0) {
			for (String name : util.getListMissingMessageProperties()) {
				System.out.println(name);
			}
			assertEquals("Wrong number of missing properties", 2, util.getListMissingMessageProperties().size());
		} else {
			assertTrue("None missing properties found!", false);
		}
	}

}
