/**
 * Copyright 2022-2026 Jan Lolling jan.lolling@gmail.com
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
package de.cimt.talendcomp.dev;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileFilter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.dom4j.Attribute;
import org.dom4j.Document;
import org.dom4j.DocumentHelper;
import org.dom4j.Element;
import org.dom4j.Node;
import org.dom4j.io.OutputFormat;
import org.dom4j.io.XMLWriter;

import de.cimt.talendcomp.dev.maven.CompDependency;

public class ComponentUtil {

	private org.apache.maven.plugin.logging.Log log = null;
	private String componentName = null;
	private String componentBaseDir = null;
	private String componentSourceBaseDir = null;
	private String componentVersion = null;
	private String componentReleaseDate = null;
	private boolean addReleaseInfoAsLabel = true;
	private Document xmlDoc = null;
	private List<JarFileArtifact> listJars = new ArrayList<JarFileArtifact>();
	private SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
	private File messagePropertiesFile = null;
	private Properties messages = new Properties();
	private List<String> listMissingMessageProperties = new ArrayList<String>();
	/** default of project.build.outputTimestamp in the super POM since Maven 3.10: not set by the project */
	public static final String SUPER_POM_OUTPUT_TIMESTAMP = "1980-02-01T00:00:00Z";
	/** names of files and folders that are never copied and do not count for the release date (matched against the name only, not the path) */
	private static final Pattern IGNORE_FILE_NAME_PATTERN = Pattern.compile("\\.svn|\\.git.*|\\.DS_Store|.*\\.class");
	private String talendLibrariesGroupId = "org.talend.libraries";
	private String talendLibrariesVersion = "6.0.0-SNAPSHOT";
	private boolean useTalendLibrariesMavenLocation = true;
	
	public static class JarFileArtifact {
		private File file;
		private String artifactId;
		private String groupId;
		private String version;
		private String expectedFileName;
		
		public String getFileName() {
			if (expectedFileName != null) {
				return expectedFileName;
			} else {
				return file.getName();
			}
		}
	}
	
	public void addJarFile(String jarFilePath, String groupId, String artifactId, String version) throws Exception {
		File jar = new File(jarFilePath);
		if (jar.exists() == false) {
			throw new Exception("jar file: " + jarFilePath + " does not exist!");
		}
		if (groupId == null || groupId.trim().isEmpty()) {
			throw new Exception("groupId cannot be null or empty");
		}
		if (artifactId == null || artifactId.trim().isEmpty()) {
			throw new Exception("artifactId cannot be null or empty");
		}
		if (version == null || version.trim().isEmpty()) {
			throw new Exception("groupId cannot be null or empty");
		}
		JarFileArtifact f = new JarFileArtifact();
		f.file = jar;
		f.groupId = groupId;
		f.artifactId = artifactId;
		f.version = version;
		listJars.add(f);
	}

	public String getComponentName() {
		return componentName;
	}

	public void setComponentName(String componentName) {
		this.componentName = componentName;
	}

	public String getComponentBaseDir() {
		return componentBaseDir;
	}

	public void setComponentBaseDir(String componentBaseDir) {
		this.componentBaseDir = componentBaseDir;
	}

	public String getComponentVersion() {
		return componentVersion;
	}

	public void setComponentVersion(String componentVersion) {
		this.componentVersion = componentVersion;
	}

	public String getComponentReleaseDate() {
		return componentReleaseDate;
	}

	public void setComponentReleaseDate(String componentReleaseDate) {
		this.componentReleaseDate = componentReleaseDate;
	}

	public boolean isAddReleaseInfoAsLabel() {
		return addReleaseInfoAsLabel;
	}

	public void setAddReleaseInfoAsLabel(boolean addReleaseInfoAsLabel) {
		this.addReleaseInfoAsLabel = addReleaseInfoAsLabel;
	}

	public String readXmlConfiguration() throws Exception {
		if (componentBaseDir == null) {
			throw new IllegalStateException("componentBaseDir not set!");
		}
		if (componentName == null) {
			throw new IllegalStateException("componentName not set!");
		}
		File dir = new File(componentBaseDir, componentName);
		File xmlFile = new File(dir, componentName + "_java.xml");
		if (xmlFile.exists() == false) {
			throw new Exception("XML configuration file: " + xmlFile.getAbsolutePath() + " does not exist!");
		}
		BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(xmlFile), "UTF-8"));
		String line = null;
		StringBuilder sb = new StringBuilder();
		while ((line = reader.readLine()) != null) {
			sb.append(line);
		}
		reader.close();
		xmlDoc = DocumentHelper.parseText(sb.toString());
		return xmlFile.getAbsolutePath();
	}

	public String writeXmlConfiguration() throws Exception {
		if (componentBaseDir == null) {
			throw new IllegalStateException("componentBaseDir not set!");
		}
		if (componentName == null) {
			throw new IllegalStateException("componentName not set!");
		}
		File dir = new File(componentBaseDir, componentName);
		File xmlFile = new File(dir, componentName + "_java.xml");
		if (xmlFile.exists() == false) {
			throw new Exception("XML configuration file: " + xmlFile.getAbsolutePath()
					+ " does not exist, but is mandatory for a Talend component!");
		}
		OutputFormat format = OutputFormat.createPrettyPrint();
		XMLWriter writer = new XMLWriter(new FileOutputStream(xmlFile), format);
		writer.write(xmlDoc);
		writer.close();
		return xmlFile.getAbsolutePath();
	}

	public int clearComponentJars() {
		if (componentBaseDir == null) {
			throw new IllegalStateException("componentBaseDir not set!");
		}
		if (componentName == null) {
			throw new IllegalStateException("componentName not set!");
		}
		File dir = new File(componentBaseDir, componentName);
		File[] files = dir.listFiles(new FilenameFilter() {

			@Override
			public boolean accept(File dir, String name) {
				return name != null && name.toLowerCase().endsWith(".jar");
			}

		});
		int count = 0;
		for (File jarFile : files) {
			if (jarFile.delete()) {
				count++;
			}
		}
		return count;
	}

	public int copyJars() throws Exception {
		if (componentBaseDir == null) {
			throw new IllegalStateException("componentBaseDir not set!");
		}
		if (componentName == null) {
			throw new IllegalStateException("componentName not set!");
		}
		int count = 0;
		File dir = new File(componentBaseDir, componentName);
		for (JarFileArtifact jarFile : listJars) {
			File sourceFile = jarFile.file;
			File targetFile = new File(dir.getAbsolutePath(), jarFile.getFileName());
			copyFile(sourceFile, targetFile);
			count++;
		}
		return count;
	}

	private String getJarNameWithoutExt(String fileName) {
		int pos = fileName.lastIndexOf(".");
		if (pos > 0) {
			return fileName.substring(0, pos);
		} else {
			return fileName;
		}
	}

	private String getReleaseDate() {
		if (componentReleaseDate == null) {
			componentReleaseDate = sdf.format(new Date());
		}
		return componentReleaseDate;
	}

	/**
	 * Sets the release date to the latest modification date of the given files and directories (searched recursively).
	 * Ignored are jar files (they are generated by this plugin) and the files of the ignore pattern (.svn, .git, .DS_Store, .class).
	 * Does nothing if a release date is already set or none of the paths contains a file.
	 * @param sources files or directories, not existing ones are skipped
	 * @return the release date as yyyyMMdd or null if no file was found
	 */
	public String setupReleaseDateFromSources(List<File> sources) {
		if (componentReleaseDate != null && componentReleaseDate.trim().isEmpty() == false) {
			return componentReleaseDate;
		}
		long latest = 0;
		for (File source : sources) {
			if (source != null) {
				latest = Math.max(latest, findLatestModified(source));
			}
		}
		if (latest > 0) {
			componentReleaseDate = sdf.format(new Date(latest));
			return componentReleaseDate;
		} else {
			return null;
		}
	}

	/**
	 * Sets the release date from the Maven property project.build.outputTimestamp (reproducible builds,
	 * set e.g. by the maven-release-plugin). Accepted like Maven does: an ISO 8601 date time
	 * (e.g. 2026-12-15T10:00:00Z, the date is taken as written) or seconds since the epoch.
	 * A value with less than 2 characters means disabled (Maven convention).
	 * The default of the super POM since Maven 3.10 (1980-02-01T00:00:00Z) means not set.
	 * Does nothing if a release date is already set.
	 * @param outputTimestamp the value of project.build.outputTimestamp, can be null
	 * @return the release date as yyyyMMdd or null if the value is not set or cannot be parsed
	 */
	public String setupReleaseDateFromOutputTimestamp(String outputTimestamp) {
		if (componentReleaseDate != null && componentReleaseDate.trim().isEmpty() == false) {
			return componentReleaseDate;
		}
		if (outputTimestamp == null || outputTimestamp.trim().length() < 2) {
			return null;
		}
		String value = outputTimestamp.trim();
		if (SUPER_POM_OUTPUT_TIMESTAMP.equals(value)) {
			return null;
		}
		String date = null;
		if (value.matches("[0-9]+")) {
			date = sdf.format(new Date(Long.parseLong(value) * 1000L));
		} else {
			DateTimeFormatter yyyyMMdd = DateTimeFormatter.ofPattern("yyyyMMdd");
			try {
				date = OffsetDateTime.parse(value).toLocalDate().format(yyyyMMdd);
			} catch (DateTimeParseException e1) {
				try {
					date = LocalDateTime.parse(value).toLocalDate().format(yyyyMMdd);
				} catch (DateTimeParseException e2) {
					try {
						date = LocalDate.parse(value).format(yyyyMMdd);
					} catch (DateTimeParseException e3) {
						warn("project.build.outputTimestamp: " + value + " is not a valid ISO 8601 date time or number of seconds, ignored.");
						return null;
					}
				}
			}
		}
		componentReleaseDate = date;
		return componentReleaseDate;
	}

	/**
	 * Sets the release date to the commit date of the last git commit that changed one of the given files or directories.
	 * Returns null (and changes nothing) if git is not available, the directory is not in a git work tree,
	 * no commit contains the sources, the sources have uncommitted changes (the date of the commit would be too old)
	 * or the repository is a shallow clone (the history is cut, e.g. in CI with fetch depth 1).
	 * Untracked or changed jar files (generated by this plugin) and files of the ignore pattern do not count as changes.
	 * Does nothing if a release date is already set.
	 * @param workDir the directory git runs in (the project base dir)
	 * @param sources files or directories, not existing ones are skipped
	 * @return the release date as yyyyMMdd or null
	 */
	public String setupReleaseDateFromGit(File workDir, List<File> sources) {
		if (componentReleaseDate != null && componentReleaseDate.trim().isEmpty() == false) {
			return componentReleaseDate;
		}
		List<String> paths = new ArrayList<String>();
		for (File source : sources) {
			if (source != null && source.exists()) {
				paths.add(source.getAbsolutePath());
			}
		}
		if (paths.isEmpty()) {
			return null;
		}
		List<String> shallow = runGit(workDir, null, "rev-parse", "--is-shallow-repository");
		if (shallow == null) {
			return null;
		}
		if (shallow.isEmpty() == false && "true".equals(shallow.get(0).trim())) {
			// the history is cut: the last fetched commit is not necessarily the last change of the sources
			info("Shallow git clone, the git commit date is not used.");
			return null;
		}
		List<String> status = runGit(workDir, paths, "status", "--porcelain", "--untracked-files=all");
		if (status == null) {
			return null;
		}
		for (String line : status) {
			if (line.length() > 3) {
				String path = line.substring(3);
				int arrow = path.indexOf(" -> ");
				if (arrow > 0) {
					path = path.substring(arrow + 4);
				}
				if (path.startsWith("\"") && path.endsWith("\"") && path.length() > 1) {
					path = path.substring(1, path.length() - 1);
				}
				if (path.toLowerCase().endsWith(".jar") == false && isIgnoredPath(path) == false) {
					info("Uncommitted changes in the sources (e.g. " + path + "), the git commit date is not used.");
					return null;
				}
			}
		}
		List<String> log = runGit(workDir, paths, "log", "-1", "--format=%ct");
		if (log == null || log.isEmpty() || log.get(0).trim().matches("[0-9]+") == false) {
			return null;
		}
		componentReleaseDate = sdf.format(new Date(Long.parseLong(log.get(0).trim()) * 1000L));
		return componentReleaseDate;
	}

	/**
	 * Runs git with the given arguments, followed by -- and the paths (if paths is not null).
	 * @return the lines of the output or null if git fails or is not available
	 */
	private List<String> runGit(File workDir, List<String> paths, String... args) {
		List<String> command = new ArrayList<String>();
		command.add("git");
		command.add("-c");
		command.add("core.quotepath=false");
		command.addAll(Arrays.asList(args));
		if (paths != null) {
			command.add("--");
			command.addAll(paths);
		}
		ProcessBuilder pb = new ProcessBuilder(command);
		pb.directory(workDir);
		pb.redirectError(ProcessBuilder.Redirect.DISCARD);
		// git status must not write the index (read only, no index.lock)
		pb.environment().put("GIT_OPTIONAL_LOCKS", "0");
		try {
			Process p = pb.start();
			List<String> lines = new ArrayList<String>();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					lines.add(line);
				}
			}
			if (p.waitFor(60, TimeUnit.SECONDS) == false) {
				p.destroyForcibly();
				debug("git " + args[0] + " timed out");
				return null;
			}
			if (p.exitValue() != 0) {
				debug("git " + args[0] + " failed with exit code " + p.exitValue());
				return null;
			}
			return lines;
		} catch (IOException e) {
			debug("git not available: " + e.getMessage());
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	private long findLatestModified(File file) {
		if (file.exists() == false || isIgnoredFileName(file.getName())) {
			return 0;
		}
		if (file.isDirectory()) {
			long latest = 0;
			File[] children = file.listFiles();
			if (children != null) {
				for (File child : children) {
					latest = Math.max(latest, findLatestModified(child));
				}
			}
			return latest;
		} else if (file.getName().toLowerCase().endsWith(".jar")) {
			return 0;
		} else {
			return file.lastModified();
		}
	}
	
	private String buildMVNAttributeForShippedJarsInTalendLib(JarFileArtifact jar) {
		StringBuilder sb = new StringBuilder();
		sb.append("mvn:");
		sb.append(talendLibrariesGroupId);
		sb.append("/");
		sb.append(getJarNameWithoutExt(jar.getFileName()));
		sb.append("/");
		sb.append(talendLibrariesVersion);
		return sb.toString();
	}
	
	private String buildMVNAttributeForShippedJarsInNativeRepo(JarFileArtifact jar) {
		StringBuilder sb = new StringBuilder();
		sb.append("mvn:");
		sb.append(jar.groupId);
		sb.append("/");
		sb.append(jar.artifactId);
		sb.append("/");
		sb.append(jar.version);
		return sb.toString();
	}
	private String buildMVNAttributeForAdditionalDependency(CompDependency dependency) {
		StringBuilder sb = new StringBuilder();
		sb.append("mvn:");
		sb.append(dependency.getGroupId());
		sb.append("/");
		sb.append(dependency.getArtifactId());
		sb.append("/");
		sb.append(dependency.getVersion());
		return sb.toString();
	}

	public void setupXMLImports(boolean keepExistingNodes, List<CompDependency> dependencies) throws Exception {
		Element importsNode = (Element) xmlDoc.selectSingleNode("/COMPONENT/CODEGENERATION/IMPORTS");
		if (importsNode == null) {
			// we must create an IMPORTS node
			Element codeGenNode = (Element) xmlDoc.selectSingleNode("/COMPONENT/CODEGENERATION");
			if (codeGenNode == null) {
				Element compNode = (Element) xmlDoc.selectSingleNode("/COMPONENT");
				if (compNode == null) {
					throw new IllegalStateException(
							"There is no COMPONENT tag. This is not a valid Talend component descriptor document!");
				} else {
					codeGenNode = compNode.addElement("CODEGENERATION");
					importsNode = codeGenNode.addElement("IMPORTS");
				}
			} else {
				importsNode = codeGenNode.addElement("IMPORTS");
			}
		}
		// remove existing IMPORT tags
		List<Node> importNodes = importsNode.selectNodes("/COMPONENT/CODEGENERATION/IMPORTS/IMPORT");
		if (keepExistingNodes == false) {
			info("    Remove existing IMPORT nodes");
			for (Node n : importNodes) {
				n.detach();
			}
			info("    ..." + importNodes.size() + " existing IMPORT nodes removed.");
		}
		// add new jars as IMPORT tags
		info("    Setup new IMPORT nodes using keepExistingNodes=" + keepExistingNodes);
		for (JarFileArtifact jar : listJars) {
			boolean moduleExists = false;
			if (keepExistingNodes) {
				debug("    Check dependency: " + jar.artifactId + " for matching with existing IMPORT nodes");
				// check if we have to set an different file name as the artifact would cause
				for (Node n : importNodes) {
					String existingModuleName = ((Element) n).attributeValue("MODULE"); 
					String jarNameWithoutVersion = jar.artifactId + ".jar";
					debug("    * Check dependency: " + jar.artifactId + " against existing MODULE: " + existingModuleName);
					if (jarNameWithoutVersion.equalsIgnoreCase(existingModuleName)) {
						jar.expectedFileName = jarNameWithoutVersion;
						debug("    Found existing import for module: " + existingModuleName + ". Set expected new file name: " + jarNameWithoutVersion);
						break;
					}
				}
				// check if an IMPORT node for the current jar already exists and do not overwrite
				for (Node n : importNodes) {
					if (jar.getFileName().equalsIgnoreCase(((Element) n).attributeValue("MODULE"))) {
						moduleExists = true;
						break;
					}
				}
			}
			if (moduleExists == false) {
				debug("    Add dependency: " + jar.artifactId + " as new IMPORT");
				Element e = importsNode.addElement("IMPORT");
				e.addAttribute("NAME", jar.artifactId);
				e.addAttribute("REQUIRED", "true");
				e.addAttribute("MODULE", jar.getFileName());
				if (useTalendLibrariesMavenLocation) {
					e.addAttribute("MVN", buildMVNAttributeForShippedJarsInTalendLib(jar));
				} else {
					e.addAttribute("MVN", buildMVNAttributeForShippedJarsInNativeRepo(jar));
				}
			}
		}

		if (dependencies == null || dependencies.isEmpty()) {
			return;
		}

		for (CompDependency dependency : dependencies) {
			final Element elem = importsNode.addElement("IMPORT");
			elem.addAttribute("NAME", dependency.getArtifactId());
			elem.addAttribute("MODULE", dependency.getDestFileName());
			elem.addAttribute("MVN", buildMVNAttributeForAdditionalDependency(dependency));
			if (dependency.isRequired()) {
				elem.addAttribute("REQUIRED", "true");
			}
			String condition = dependency.getRequiredIf();
			if (condition != null && !condition.trim().isEmpty()) {
				elem.addAttribute("REQUIRED_IF", condition);
			}
		}
	}

	public void setupXMLReleaseLabel() {
		Element headerNode = (Element) xmlDoc.selectSingleNode("/COMPONENT/HEADER");
		headerNode.addAttribute("RELEASE_DATE", getReleaseDate());
		if (componentVersion != null && componentVersion.trim().isEmpty() == false) {
			// prevent version prefixes like SNAPSHOT or RELEASE with a minus
			int pos = componentVersion.indexOf("-");
			if (pos > 1) {
				headerNode.addAttribute("VERSION", componentVersion.substring(0, pos));
			} else {
				headerNode.addAttribute("VERSION", componentVersion);
			}
		}
		Element advancedParams = (Element) xmlDoc.selectSingleNode("/COMPONENT/ADVANCED_PARAMETERS");
		if (advancedParams == null) {
			throw new IllegalStateException(
					"There is no ADVANCED_PARAMETERS tag. This is not a valid Talend component descriptor document!");
		} else {
			// remove old node
			List<Node> releaseNodes = xmlDoc.selectNodes("/COMPONENT/ADVANCED_PARAMETERS/PARAMETER");
			for (Node e : releaseNodes) {
				Attribute attr = ((Element) e).attribute("NAME");
				if (attr != null) {
					String name = attr.getText();
					if (name != null && name.startsWith("RELEASE_LABEL")) {
						e.detach();
					}
				}
			}
			Element releaseElement = advancedParams.addElement("PARAMETER")
					.addAttribute("NAME", "RELEASE_LABEL_" + getReleaseDate()).addAttribute("FIELD", "LABEL")
					.addAttribute("COLOR", "0;0;0")
					.addAttribute("NUM_ROW", "900");
			releaseElement.addElement("DEFAULT")
					.addText("Release: " + componentVersion + " build at: " + getReleaseDate());
		}
	}

	private String readDefaultMessageProperties() throws Exception {
		if (componentBaseDir == null) {
			throw new IllegalStateException("componentBaseDir not set!");
		}
		if (componentName == null) {
			throw new IllegalStateException("componentName not set!");
		}
		File dir = new File(componentBaseDir, componentName);
		messagePropertiesFile = new File(dir, componentName + "_messages.properties");
		if (messagePropertiesFile.exists() == false) {
			throw new Exception("Message properties file: " + messagePropertiesFile.getAbsolutePath()
					+ " does not exist, but is mandatory for a Talend component!");
		}
		FileInputStream in = new FileInputStream(messagePropertiesFile);
		messages.load(in);
		in.close();
		return messagePropertiesFile.getAbsolutePath();
	}
	
	private void checkMissingMessageProperty(String key) {
		if (messages.containsKey(key) == false) {
			if (listMissingMessageProperties.contains(key) == false) {
				listMissingMessageProperties.add(key);
			}
		}
	}

	public String checkMissingMessageProperties() throws Exception {
		String fileName = readDefaultMessageProperties();
		listMissingMessageProperties.clear();
		// read simple parameter names
		List<Node> paramNameNodes = xmlDoc.selectNodes("/COMPONENT/*/PARAMETER[@FIELD!='LABEL']/@NAME");
		for (Node node : paramNameNodes) {
			String name = node.getStringValue().trim();
			if ("PROPERTY".equals(name) == false) {
				String key = name + ".NAME";
				checkMissingMessageProperty(key);
			}
		}
		// read closed list parameters
		paramNameNodes = xmlDoc.selectNodes("/COMPONENT/*/PARAMETER[@FIELD ='CLOSED_LIST' or @FIELD='TABLE']/@NAME");
		for (Node node : paramNameNodes) {
			String name = node.getStringValue().trim();
			List<Node> itemNodes1 = xmlDoc.selectNodes("/COMPONENT/*/PARAMETER[@NAME='" + name + "']/ITEMS/ITEM/@NAME");
			for (Node itemNode1 : itemNodes1) {
				String itemNodeName1 = itemNode1.getStringValue().trim();
				String key1 = name + ".ITEM." + itemNodeName1;
				checkMissingMessageProperty(key1);
				// check list in items
				List<Node> itemNodes2 = xmlDoc.selectNodes("/COMPONENT/*/PARAMETER[@NAME='" + name
						+ "']/ITEMS/ITEM[@NAME='" + itemNodeName1 + "']/ITEMS/ITEM/@NAME");
				for (Node itemNode2 : itemNodes2) {
					String itemNodeName2 = itemNode2.getStringValue().trim();
					String key2 = key1 + ".ITEM." + itemNodeName2;
					checkMissingMessageProperty(key2);
				}
			}
		}
		// read group names
		List<Node> paramGroupNodes = xmlDoc.selectNodes("/COMPONENT/*/PARAMETER/@GROUP");
		for (Node node : paramGroupNodes) {
			String name = node.getStringValue().trim();
			if ("PROPERTY".equals(name) == false) {
				String key = name + ".NAME";
				checkMissingMessageProperty(key);
			}
		}
		// read return value names
		paramNameNodes = xmlDoc.selectNodes("/COMPONENT/RETURNS/RETURN/@NAME");
		for (Node node : paramNameNodes) {
			String name = node.getStringValue().trim();
			String key = name + ".NAME";
			checkMissingMessageProperty(key);
		}
		// read connector names
		paramNameNodes = xmlDoc.selectNodes("/COMPONENT/CONNECTORS/CONNECTOR/@NAME");
		for (Node node : paramNameNodes) {
			String name = node.getStringValue().trim();
			String keyMenu = name + ".MENU";
			checkMissingMessageProperty(keyMenu);
			String keyLink = name + ".LINK";
			checkMissingMessageProperty(keyLink);
		}
		String longNameKey = "LONG_NAME";
		checkMissingMessageProperty(longNameKey);
		return fileName;
	}

	public List<String> getListMissingMessageProperties() {
		return listMissingMessageProperties;
	}

	public String getComponentSourceBaseDir() {
		return componentSourceBaseDir;
	}

	public void setComponentSourceBaseDir(String componentSourceBaseDir) {
		this.componentSourceBaseDir = componentSourceBaseDir;
	}

	public int copyResources() throws Exception {
		if (componentName == null) {
			throw new Exception("componentName not set!");
		}
		if (componentSourceBaseDir == null || componentSourceBaseDir.trim().isEmpty()) {
			throw new Exception("copyResources failed: componentSourceBaseDir is not set!");
		}
		File sourceDir = new File(componentSourceBaseDir, componentName);
		if (sourceDir.exists() == false) {
			throw new Exception("copyResources failed: sourceDir: " + sourceDir.getAbsolutePath()
					+ " does not exists or is not readable!");
		}
		if (componentBaseDir == null || componentBaseDir.trim().isEmpty()) {
			throw new Exception("copyResources failed: componentBaseDir is not set!");
		}
		File targetDir = new File(componentBaseDir, componentName);
		if (targetDir.exists() == false) {
			targetDir.mkdirs();
		} else {
			// canonical: the same folder given relative and absolute must not be cleaned (it is the source)
			if (targetDir.getCanonicalFile().equals(sourceDir.getCanonicalFile())) {
				return -1;
			}
			cleanTarget(targetDir);
		}
		if (targetDir.exists() == false) {
			throw new Exception("copyResources failed: componentBaseDir: " + targetDir.getAbsolutePath()
					+ " does not exist and cannot be created!");
		}
		return copyTree(sourceDir, targetDir);
	}

	/**
	 * Copies the content of sourceDir into targetDir, including sub folders. Ignored names (see {@link #isIgnoredFileName(String)}) are skipped.
	 * @return the number of copied files
	 */
	private int copyTree(File sourceDir, File targetDir) throws Exception {
		File[] sourceFiles = sourceDir.listFiles(new FileFilter() {

			@Override
			public boolean accept(File pathname) {
				return isIgnoredFileName(pathname.getName()) == false;
			}
		});
		if (sourceFiles == null) {
			throw new Exception("Cannot read the folder: " + sourceDir.getAbsolutePath());
		}
		int count = 0;
		for (File source : sourceFiles) {
			File target = new File(targetDir, source.getName());
			if (source.isDirectory()) {
				if (target.exists() == false && target.mkdirs() == false) {
					throw new Exception("Cannot create the folder: " + target.getAbsolutePath());
				}
				count = count + copyTree(source, target);
			} else {
				copyFile(source, target);
				count++;
			}
		}
		return count;
	}

	/**
	 * Deletes the content of targetDir, including sub folders. The folder itself stays.
	 * A symbolic link is deleted as link, its target is not touched.
	 * A file that cannot be deleted (e.g. locked) is reported as warning, as before.
	 */
	private void cleanTarget(File targetDir) {
		File[] files = targetDir.listFiles();
		if (files != null) {
			for (File f : files) {
				if (f.isDirectory() && Files.isSymbolicLink(f.toPath()) == false) {
					cleanTarget(f);
				}
				if (f.delete() == false) {
					warn("Cannot delete: " + f.getAbsolutePath());
				}
			}
		}
	}

	public int copyComponentFilesToStudio(String studioUserComponentFolder) throws Exception {
		int numFiles = 0;
		File targetDir = new File(studioUserComponentFolder, componentName);
		if (targetDir.exists()) {
			cleanTarget(targetDir);
		} else {
			targetDir.mkdirs();
		}
		File baseCompDir = new File(componentBaseDir, componentName);
		try {
			numFiles = copyTree(baseCompDir, targetDir);
		} catch (Exception e) {
			throw new Exception("copyComponentFilesToStudio for component " + componentName + " failed.", e);
		}
		return numFiles;
	}
	
	private void copyFile(File source, File target) throws Exception {
		debug("    Copy file: from " + source.getAbsolutePath() + " to " + target.getAbsolutePath());
		if (source.exists() == false || source.canRead() == false) {
			throw new Exception("Copy file: " + source.getAbsolutePath() + " failed: file does not exist.");
		}
		if (target.equals(source)) {
			throw new Exception("Copy source file: " + source.getAbsolutePath() + " to target file: "
					+ target.getAbsolutePath() + " failed: Source and target are the same.");
		}
		BufferedOutputStream bo = new BufferedOutputStream(new FileOutputStream(target));
		BufferedInputStream bi = new BufferedInputStream(new FileInputStream(source));
		byte[] buffer = new byte[1024];
		int len = 0;
		Exception ex = null;
		try {
			while ((len = bi.read(buffer)) != -1) {
				bo.write(buffer, 0, len);
			}
		} catch (Exception e) {
			ex = e;
		} finally {
			if (bo != null) {
				bo.flush();
				bo.close();
			}
			if (bi != null) {
				bi.close();
			}
		}
		if (ex != null) {
			throw new Exception("Copy source: " + source.getAbsolutePath() + " to target: " + target.getAbsolutePath() + " failed: " + ex.getMessage(), ex);
		}
	}

	/**
	 * @param name the name of a file or folder (without path)
	 * @return true if it is .svn, .git (and .gitignore, .gitattributes ...), .DS_Store or a .class file
	 */
	public static boolean isIgnoredFileName(String name) {
		return name != null && IGNORE_FILE_NAME_PATTERN.matcher(name).matches();
	}

	/**
	 * @param path a relative path (separator / or \\)
	 * @return true if one of its names is ignored (see {@link #isIgnoredFileName(String)})
	 */
	public static boolean isIgnoredPath(String path) {
		if (path != null) {
			for (String name : path.split("[/\\\\]")) {
				if (isIgnoredFileName(name)) {
					return true;
				}
			}
		}
		return false;
	}

	public String getTalendLibrariesGroupId() {
		return talendLibrariesGroupId;
	}

	public void setTalendLibrariesGroupId(String groupIdTalendLibraries) {
		this.talendLibrariesGroupId = groupIdTalendLibraries;
	}

	public String getTalendLibrariesVersion() {
		return talendLibrariesVersion;
	}

	public void setTalendLibrariesVersion(String versionTalendLibraries) {
		this.talendLibrariesVersion = versionTalendLibraries;
	}

	public boolean isUseTalendLibrariesMavenLocation() {
		return useTalendLibrariesMavenLocation;
	}

	public void setUseTalendLibrariesMavenLocation(boolean useArtificialTalendMavenRepo) {
		this.useTalendLibrariesMavenLocation = useArtificialTalendMavenRepo;
	}

	public void setLog(org.apache.maven.plugin.logging.Log log) {
		this.log = log;
	}
	
	public void info(String message) {
		if (log != null) {
			log.info(message);
		}
	}

	public void warn(String message) {
		if (log != null) {
			log.warn(message);
		}
	}

	public void debug(String message) {
		if (log != null) {
			log.debug(message);
		}
	}

}
