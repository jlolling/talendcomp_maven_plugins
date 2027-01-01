/**
 * Copyright 2024-2026 Jan Lolling jan.lolling@gmail.com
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
package de.cimt.talendcomp.dev.maven;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.model.Resource;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import de.cimt.talendcomp.dev.ComponentUtil;
import de.cimt.talendcomp.dev.JETFileChecker;

/**
 * Mojo steering the whole build process for a JET based component
 * @author dkoch, jlolling
 */
// COMPILE_PLUS_RUNTIME: dependencies with scope runtime are needed in the job too (e.g. grpc-protobuf-lite of grpc-protobuf)
// bound to the phase install: it runs once after the project jar is built (package) and tested,
// without forking an own lifecycle for every component execution
@Mojo(name = "component", requiresDependencyResolution = ResolutionScope.COMPILE_PLUS_RUNTIME, defaultPhase = LifecyclePhase.INSTALL)
public class ComponentDeploymentMojo extends AbstractMojo {

    @Parameter
    private String componentName;

    @Parameter(defaultValue = "${project.basedir}/target/components/")
    private String componentBaseDir;
    
    @Parameter
    private String studioUserComponentFolder;

    /**
     * Folder that contains the component source folders.
     * @deprecated since 5.2.1: keep the component sources in the default folder src/main/components/ and do not configure this parameter.
     * A folder outside the project or equal to the target folder breaks the release date and the clean up of the target.
     */
    @Deprecated
    @Parameter(defaultValue = "${project.basedir}/src/main/components/")
    private String copyFromSourceBaseDir;
    
    @Parameter(defaultValue = "${project.version}")
    private String componentVersion;
    
    @Parameter
    private String componentReleaseDate;

    /**
     * If componentReleaseDate and project.build.outputTimestamp are not set: true uses the date of the last git commit
     * of the sources (component folder, main source and resource folders, pom.xml) or their latest modification date,
     * false uses the current date.
     */
    @Parameter(defaultValue = "true")
    private boolean releaseDateFromSources;

    /**
     * Since 5.2: if releaseDateFromSources is true, use the date of the last git commit of the sources
     * (unless they have uncommitted changes). false uses only the modification dates of the files.
     */
    @Parameter(defaultValue = "true")
    private boolean releaseDateFromGit;

    /**
     * Since 5.2: the Maven property for reproducible builds (ISO 8601 or seconds since the epoch).
     * If set, it is the release date (after componentReleaseDate).
     */
    @Parameter(defaultValue = "${project.build.outputTimestamp}")
    private String outputTimestamp;

    @Parameter(defaultValue = "${project}", readonly = true)
    private MavenProject project;
    
    @Parameter(defaultValue = "true")
    private boolean addReleaseLabel;
    
    @Parameter(defaultValue = "true")
    private boolean checkMessageProperties;
    
    @Parameter(defaultValue = "false")
    private boolean noJars;
    
    @Parameter
    private String jarExcludePattern;

    @Parameter(defaultValue = "false")
    private boolean keepImports;
    
    @Parameter(defaultValue = "true")
    private boolean useTalendLibrariesMavenLocation;

    @Parameter(defaultValue = "true")
    private boolean checkJetFiles;
    
    @Parameter(defaultValue = "org.talend.libraries")
    private String talendLibrariesGroupId;

    @Parameter(defaultValue = "6.0.0")
    private String talendLibrariesVersion;
    
    /**
     * Comma separated list of scopes to be excluded. Default: system, test, provided.
     * Dependencies with scope compile and runtime are added to the component.
     * Add runtime to the list to get the behavior of versions before 4.1 (compile scope only).
     */
    @Parameter(defaultValue = "system,test,provided")
    private String excludeScopes;

    /**
     * Collection of Components Dependency needed at runtime. These elements will NOT be bundled with component
     * but registered as dependency
     */
    @Parameter
    private List<CompDependency> compDependencies;

    private Pattern pattern = null;

    private boolean filterJarFile(String jarFileName) {
        if (jarExcludePattern != null && jarExcludePattern.trim().isEmpty() == false) {
            if (pattern == null) {
                pattern = Pattern.compile(jarExcludePattern, Pattern.CASE_INSENSITIVE);
            }
            return pattern
                    .matcher(jarFileName)
                    .find() == false;
        } else {
            return true;
        }
    }

    private File resolveProjectPath(String path) {
        File f = new File(path);
        if (f.isAbsolute() == false) {
            f = new File(project.getBasedir(), path);
        }
        return f;
    }

    /**
     * Release date, in this order (the first one found wins):
     * project.build.outputTimestamp, the date of the last git commit of the files the component is made of
     * (its folder in copyFromSourceBaseDir, the main sources and resources of the project jar and the pom.xml),
     * the latest modification date of these files. componentReleaseDate is checked before, the current date is the fallback.
     * Must run before the resources are copied, because copying sets new modification dates in the target.
     */
    private void setupReleaseDate(ComponentUtil util) {
        String date = util.setupReleaseDateFromOutputTimestamp(outputTimestamp);
        if (date != null) {
            getLog().info("Release date from project.build.outputTimestamp: " + date);
            return;
        }
        if (releaseDateFromSources == false) {
            return;
        }
        List<File> sources = new ArrayList<File>();
        sources.add(new File(resolveProjectPath(copyFromSourceBaseDir), componentName));
        for (String root : project.getCompileSourceRoots()) {
            sources.add(resolveProjectPath(root));
        }
        for (Resource res : project.getResources()) {
            sources.add(resolveProjectPath(res.getDirectory()));
        }
        if (project.getFile() != null) {
            sources.add(project.getFile());
        }
        if (releaseDateFromGit) {
            date = util.setupReleaseDateFromGit(project.getBasedir(), sources);
            if (date != null) {
                getLog().info("Release date from the last git commit of the sources: " + date);
                return;
            }
        }
        date = util.setupReleaseDateFromSources(sources);
        if (date != null) {
            getLog().info("Release date from the latest modified source file: " + date);
        } else {
            getLog().info("No source files found, release date is the current date.");
        }
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (componentName == null || componentName.trim().isEmpty()) {
            throw new MojoFailureException("componentName is not set!");
        }
        // null if configured as empty element (the default does not apply then),
        // a not existing folder is created in copyResources (which fails if it cannot be created)
        if (componentBaseDir == null || componentBaseDir.trim().isEmpty()) {
            throw new MojoFailureException("componentBaseDir is not set!");
        }
        getLog().info("############ Setup component: " + componentName + " with base dir: " + componentBaseDir);
        ComponentUtil util = new ComponentUtil();
        util.setLog(getLog());
        util.setUseTalendLibrariesMavenLocation(useTalendLibrariesMavenLocation);
        util.setTalendLibrariesGroupId(talendLibrariesGroupId);
        util.setTalendLibrariesVersion(talendLibrariesVersion);
        File baseDir = new File(componentBaseDir);
        if (baseDir.isAbsolute() == false) {
        	baseDir = new File(project.getBasedir(), componentBaseDir);
        }
        // a relative path is relative to the project, not to the current directory of the Maven process
        util.setComponentBaseDir(baseDir.getAbsolutePath());
        util.setComponentName(componentName);
        util.setComponentVersion(componentVersion);
        util.setComponentReleaseDate(componentReleaseDate);
        if (addReleaseLabel && (componentReleaseDate == null || componentReleaseDate.trim().isEmpty())) {
            setupReleaseDate(util);
        }
        if (noJars == false) {
            getLog().info("Check dependencies and collect artifact jar files...");
            if (jarExcludePattern != null && jarExcludePattern.trim().isEmpty() == false) {
                getLog().info("   use exclude regex pattern: " + jarExcludePattern);
            }
            Artifact mainArtifact = project.getArtifact();
            if (mainArtifact != null) {
                try {
                    String path = mainArtifact.getFile().getAbsolutePath();
                    if (filterJarFile(path)) {
                        try {
                            util.addJarFile(path, mainArtifact.getGroupId(), mainArtifact.getArtifactId(), mainArtifact.getVersion());
                            getLog().info("    file: " + path);
                        } catch (Exception e) {
                            throw new MojoExecutionException("Main artifact: " + mainArtifact + ": failed get jar file: " + mainArtifact.getFile().getAbsolutePath());
                        }
                    }
                } catch (java.lang.NullPointerException npe) {
                    if (!project.getPackaging().equalsIgnoreCase("jar")) {
                        getLog().warn("No local jar is created!");
                    } else {
                        throw new MojoExecutionException("The project jar file does not exist. Run the build with the lifecycle phase install (mvn install) instead of calling the goal component directly.");
                    }
                }
            }
        	getLog().debug("Dependencies found:");
            @SuppressWarnings("unchecked")
            Set<Artifact> artifacts = project.getArtifacts(); 
            for (Artifact a : artifacts) {
            	getLog().debug("    " + a.getArtifactId() + ":" + a.getVersion() + " scope: " + a.getScope());
            }
   
            List<String> excludeScopesList = new ArrayList<String>();
            if (excludeScopes != null && !excludeScopes.trim().isEmpty()) {
                excludeScopesList.addAll( Arrays.<String>asList( excludeScopes.toLowerCase().split("\\s*,\\s*") ) );
            }
            getLog().info("Collect project artifacts without scope " + excludeScopesList);
            for (Artifact a : artifacts) {
                if ( !excludeScopesList.contains( a.getScope()) ) {
                    String path = a.getFile().getAbsolutePath();
                    if (filterJarFile(path)) {
                        try {
                            getLog().info("      Add file: " + path);
                            util.addJarFile(path, a.getGroupId(), a.getArtifactId(), a.getVersion());
                        } catch (Exception e) {
                            throw new MojoExecutionException("Artifact: " + a + ": failed get jar file: " + path);
                        }
                    }
                }
            }
        }
        
        try {
            File sourceDir = new File(copyFromSourceBaseDir);
            if (sourceDir.isAbsolute() == false) {
                sourceDir = new File(project.getBasedir().getAbsolutePath(), copyFromSourceBaseDir);
            }
            getLog().info("Clean target and copy resources from source base dir: " + sourceDir.getAbsolutePath());
            util.setComponentSourceBaseDir(sourceDir.getAbsolutePath());
            int count = util.copyResources();
            if (count == -1) {
                getLog().info("    Source and target component folder are the same. No cleanup proceeded and no files copied.");
            } else {
                getLog().info("    " + count + " files copied.");
            }
        } catch (Exception e) {
            MojoFailureException me = new MojoFailureException("Copy resources from source failed: " + e.getMessage(), e);
            throw me;
        }
        getLog().info("Read component XML configuration...");
        try {
            String xmlFilePath = util.readXmlConfiguration();
            getLog().info("    XML configuration file: " + xmlFilePath + " sucessfully read");
        } catch (Exception e) {
            MojoFailureException me = new MojoFailureException("Read XML configuration failed: " + e.getMessage(), e);
            throw me;
        }
        getLog().info("Remove previous jars from component...");
        try {
            int count = util.clearComponentJars();
            getLog().info("    " + count + " old jars deleted.");
        } catch (Exception e) {
            MojoFailureException me = new MojoFailureException("Remove previous jars from component failed: " + e.getMessage(), e);
            throw me;
        }
        getLog().info("Process component XML configuration...");
        try {
            getLog().info("    Setup imports "+ (keepImports ? "keeping" : "removing") +"  existing values ...");
            util.setupXMLImports( keepImports, compDependencies  );
            
            if (addReleaseLabel) {
                getLog().info("    Setup release and version info...");
                util.setupXMLReleaseLabel();
            }
            getLog().info("    Done.");
        } catch (Exception e) {
            MojoFailureException me = new MojoFailureException("Process component XML configuration failed: " + e.getMessage(), e);
            throw me;
        }
        getLog().info("Write back component XML configuration...");
        try {
            String xmlFilePath = util.writeXmlConfiguration();
            getLog().info("    XML configuration file: " + xmlFilePath + " successfully written.");
        } catch (Exception e) {
            MojoFailureException me = new MojoFailureException("Write back component XML configuration failed: " + e.getMessage(), e);
            throw me;
        }
        if (noJars == false) {
            try {
                getLog().info("Copy jars into component...");
                int count = util.copyJars();
                getLog().info("    " + count + " jars copied.");
            } catch (Exception e) {
                MojoFailureException me = new MojoFailureException("Copy jars into component failed: " + e.getMessage(), e);
                throw me;
            }
        }
        if (checkMessageProperties) {
            getLog().info("Check message properties...");
            try {
                String fileName = util.checkMissingMessageProperties();
                getLog().info("    Read message properties file: " + fileName);
                List<String> missingProperties = util.getListMissingMessageProperties();
                if (missingProperties != null && missingProperties.isEmpty() == false) {
                    StringBuilder sb = new StringBuilder();
                    for (String key : missingProperties) {
                        sb.append(key);
                        sb.append("\n");
                    }
                    throw new MojoFailureException("Found " + missingProperties.size() + " missing message properties:\n" + sb.toString());
                }
            } catch (Exception e) {
                if (e instanceof MojoFailureException) {
                    throw (MojoFailureException) e;
                } else {
                    MojoFailureException me = new MojoFailureException("Check message message properties failed: " + e.getMessage(), e);
                    throw me;
                }
            }
        }
        if (checkJetFiles) {
            // the component folder: a relative copyFromSourceBaseDir is relative to the project
            // (before 5.2.1 the component name was missing then and no JET file was checked)
            File sourceDir = new File(resolveProjectPath(copyFromSourceBaseDir), componentName);
            getLog().info("Check JET files from component dir: " + sourceDir.getAbsolutePath());
        	JETFileChecker checker = new JETFileChecker(sourceDir.getAbsolutePath());
        	try {
        		File[] jetFiles = checker.listJetFiles();
        		if (jetFiles == null || jetFiles.length == 0) {
        			getLog().info("    no JET files found.");
        			jetFiles = new File[0];
        		}
        		for (File jetFile : jetFiles) {
        			getLog().info("    check file: " + jetFile);
        			String checkResult = checker.checkJetFile(jetFile);
        			if (checkResult != null) {
        				throw new MojoFailureException("Check JET file: " + jetFile.getAbsolutePath() + " failed: " + checkResult);
        			}
        		}
            } catch (Exception e) {
                if (e instanceof MojoFailureException) {
                    throw (MojoFailureException) e;
                } else {
                    MojoFailureException me = new MojoFailureException("Check JET files failed: " + e.getMessage(), e);
                    throw me;
                }
            }
        }
        if (studioUserComponentFolder != null && studioUserComponentFolder.trim().isEmpty() == false) {
        	File dir = new File(studioUserComponentFolder);
        	if (dir.exists() == false) {
        		throw new MojoFailureException("Copy component to target studio folder failed: Directory " + dir.getAbsolutePath() + " does not exist.");
        	} else if (dir.isDirectory() == false) {
        		throw new MojoFailureException("Copy component to target studio folder failed: Path " + dir.getAbsolutePath() + " is not a directory.");
        	}
        	try {
        		getLog().info("Copy component files to studio custom component dir: " + studioUserComponentFolder);
				int numFilesCopied = util.copyComponentFilesToStudio(studioUserComponentFolder);
				getLog().info("    " + numFilesCopied + " files copied.");
			} catch (Exception e) {
				throw new MojoFailureException("Copy component to target studio folder failed.", e);
			}
        }
        getLog().info("Finished.");
    }

}
