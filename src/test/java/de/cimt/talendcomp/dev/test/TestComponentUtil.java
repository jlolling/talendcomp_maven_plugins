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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.stream.Stream;

import org.junit.Before;
import org.junit.Test;

import de.cimt.talendcomp.dev.ComponentUtil;

public class TestComponentUtil {

	private static final Path SOURCE_COMPONENTS_DIR = Paths.get("src/test/components");
	// the test changes the component files (release date, IMPORTs, jars), therefore it works on a copy in target
	private static final Path TEST_COMPONENTS_DIR = Paths.get("target/test-components");

	@Before
	public void copyComponents() throws IOException {
		deleteRecursively(TEST_COMPONENTS_DIR);
		try (Stream<Path> paths = Files.walk(SOURCE_COMPONENTS_DIR)) {
			for (Path source : (Iterable<Path>) paths::iterator) {
				Path target = TEST_COMPONENTS_DIR.resolve(SOURCE_COMPONENTS_DIR.relativize(source));
				if (Files.isDirectory(source)) {
					Files.createDirectories(target);
				} else {
					Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	private static void deleteRecursively(Path dir) throws IOException {
		if (Files.exists(dir)) {
			try (Stream<Path> paths = Files.walk(dir)) {
				paths.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
			}
		}
	}

	@Test
	public void testReadAndWrite() throws Exception {
		ComponentUtil util = new ComponentUtil();
		util.addJarFile("src/test/resources/jlo-talendcomp-json-13.2.jar", "de.jlo.talendcomp", "jlo-talendcomp-json", "13.2");
		util.setComponentBaseDir(TEST_COMPONENTS_DIR.toString() + "/");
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
