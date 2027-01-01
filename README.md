# Maven plugin to setup a Talend component

This plugin is bound to the phase `install` (since version 5.0, before it was `package`). Build a component project with `mvn install` (or `mvn clean install`); `mvn package` does not set up the components anymore.
The goal runs once per component after the project jar is built and tested; it does not fork an own lifecycle anymore (up to version 4.1 the whole build up to `package` ran again for every component).

The plugin performes for a talend component following tasks:
* can copy the resources of an component from a source dir to a target dir before starting the processing
* adds the necessary libraries according to the project dependencies to the component and deletes obsolete libs
* Setup the IMPORT tags in the component XML configuration file
* Setup the release date tag of the component and adds in the advanced settings a label showing release date and version
* Setup the component version according to the project version
* Checks the message properties (only the default) if all necessary message keys exist.
* Checks the messages if the LONG_NAME property is present - needed to show a meaningful tool-tip for the component in the palette.
* Checks the JET files for inconsistency of JET code marks (<% , %>) - per default this check is enabled. Before version 5.2.1 the check found no files if `copyFromSourceBaseDir` was a relative path (it looked into the parent folder of the component).
* Can now setup the module maven location in the native maven way instead of the terrible org.talend.libraries maven location. Please set the tag useTalendLibrariesMavenLocation to false. It works since Talend version 8!

## Compatibility
Components built with this plugin work in Talend Studio and in [Talaxie](https://talaxie.github.io/) ([talaxie.deilink.fr](https://talaxie.deilink.fr)), the open source alternative to Talend Studio.

To use it in your own Talend component project use this plugin configuration. You can set configuration parameters in context of an execution of in for all executions.
If you have more than one component in your project, use multiple executions, this example assumes 2 components. It is helpful to use the component name as id

If you leaf out the tag **copyFromSourceBaseDir** the plugin will use the path ```src/main/components``` for the component JET code sources and if you leaf out the tag **componentBaseDir** the plugin will use the path ```target/components``` for the final component files. I highly recommend do not use them anymore!

Since version 5.2.1 the parameter **copyFromSourceBaseDir** is deprecated: Maven warns if a pom configures it. Move the component sources to `src/main/components/<componentName>` and remove the parameter. It will be removed in a future major version.

```xml
<plugin>
	<groupId>de.cimt.talendcomp</groupId>
	<artifactId>cimt-talendcomp-maven-plugin</artifactId>
	<version>5.2.1</version>
	<configuration>
		<checkMessageProperties>true</checkMessageProperties>
		<useTalendLibrariesMavenLocation>false</useTalendLibrariesMavenLocation> <!-- attribute to prevent org.talend.libraries location -->
		<studioUserComponentFolder>/Data/Talend/Studio/talend_user_components</studioUserComponentFolder> <!-- you can also better use a property from .m2/settings.xml -->
	</configuration>
	<executions>
		<execution>
			<id>tComponent1</id>
			<goals>
				<goal>component</goal>
			</goals>
			<configuration>
				<componentName>tComponent1</componentName>
				<componentReleaseDate>20170106</componentReleaseDate>
				<noJars>false</noJars>
				<jarExcludePattern>log4j</jarExcludePattern>
			</configuration>
		</execution>
		<execution>
			<id>tComponent2</id>
			<goals>
				<goal>component</goal>
			</goals>
			<configuration>
				<componentName>tComponent2</componentName>
				<noJars>true</noJars>
			</configuration>
		</execution>
	</executions>
</plugin>
```
Only the configuration parameter `componentName` is mandatory.

The other parameters will be filled with default values (the current values here).

The release date of the component (`RELEASE_DATE` and the release label) is, in this order:
1. the parameter `componentReleaseDate` (format `yyyyMMdd`), if set,
2. since version 5.2: the Maven property `project.build.outputTimestamp` (reproducible builds, e.g. `<project.build.outputTimestamp>2026-12-15T10:00:00Z</project.build.outputTimestamp>`, set at release time by the `maven-release-plugin`), if the project sets it. Accepted are an ISO 8601 date time (the date is taken as written) or seconds since the epoch. The default of the super POM since Maven 3.10 (`1980-02-01T00:00:00Z`) does not count.
3. since version 5.2: the date of the last git commit that changed the sources of the component: its folder in `copyFromSourceBaseDir` (default `src/main/components/<componentName>`), the main source and resource folders of the project (`src/main/java`, `src/main/resources`) and the `pom.xml`. It is not used if these sources have uncommitted changes (untracked or changed jar files do not count), if the project is not in a git work tree, if git is not installed or (since version 5.2.1) if the repository is a shallow clone (e.g. CI with fetch depth 1: the history is cut, the date of the last fetched commit would be wrong). With `<releaseDateFromGit>false</releaseDateFromGit>` this step is skipped.
4. since version 5.1: the latest modification date of the same source files. Jar files and the ignored files (see below) do not count. A rebuild without changes keeps the release date.
Note: a fresh `git clone` or checkout sets the modification date of the checked out files to the current date (step 3 avoids this).
5. the current date.

Ignored files are never copied into the component and do not count for the release date: `.svn`, `.git`, names starting with `.git` (e.g. `.gitignore`), `.DS_Store` and `*.class`. Since version 5.2.1 only the name of the file or folder is compared. Before, the pattern was searched in the whole path, so a folder like `e2e-git` or `myclass` anywhere in the path excluded all files.

Since version 5.2.1 sub folders of the component folder are copied (into `componentBaseDir` and into `studioUserComponentFolder`), and sub folders left by a former build are removed from the target. Before, a sub folder let the build fail. A relative `componentBaseDir` is relative to the project folder (before 5.2.1: to the current directory of the Maven process).

With `<releaseDateFromSources>false</releaseDateFromSources>` the steps 3 and 4 are skipped and the release date is the current date unless set by step 1 or 2 (behavior before 5.1). Since version 5.1 the plugin needs Java 17.

The parameter `noJars` prevents the plugin from adding jar files and adding IMPORT tags. This is useful if you have multiple components depending from another component which carries all libraries.

If some components needs dedicated jars and other don't you can use the `jarExcludePattern` to exclude with regex expressions jars from being used with the current executed component.

The plugin adds all project dependencies to the component except those with a scope listed in `excludeScopes` (default: `system,test,provided`).
Since version 4.1 this includes dependencies with scope `runtime`. Libraries often need their runtime dependencies in the job, e.g. `grpc-protobuf` needs `grpc-protobuf-lite`; before 4.1 these jars were missing and the job failed with a `NoClassDefFoundError`.
To get the behavior of earlier versions (scope `compile` only), add `runtime` to the list:

```xml
<excludeScopes>system,test,provided,runtime</excludeScopes>
```

Use the scope `provided` for libraries the Talend job runtime already has (e.g. `log4j-api`), so the component does not ship its own copy.

This is a typical maven log output:
```
[INFO] --- cimt-talendcomp-maven-plugin:4.0:component (tFileExcelWorkbookOpen) @ jlo-talendcomp-excel ---
[INFO] ############ Setup component: tFileExcelWorkbookOpen with base dir: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/talend_component
[INFO] Check dependencies and collect artifact jar files...
[INFO]     file: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/target/jlo-talendcomp-excel-13.5.jar
[INFO] Collect project artifacts without scope [system, test, provided]
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/poi/poi-ooxml/4.1.2/poi-ooxml-4.1.2.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/poi/poi/4.1.2/poi-4.1.2.jar
[INFO]       Add file: /Users/jan/.m2/repository/commons-codec/commons-codec/1.13/commons-codec-1.13.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/commons/commons-collections4/4.4/commons-collections4-4.4.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/commons/commons-math3/3.6.1/commons-math3-3.6.1.jar
[INFO]       Add file: /Users/jan/.m2/repository/com/zaxxer/SparseBitSet/1.2/SparseBitSet-1.2.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/poi/poi-ooxml-schemas/4.1.2/poi-ooxml-schemas-4.1.2.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/xmlbeans/xmlbeans/3.1.0/xmlbeans-3.1.0.jar
[INFO]       Add file: /Users/jan/.m2/repository/org/apache/commons/commons-compress/1.19/commons-compress-1.19.jar
[INFO]       Add file: /Users/jan/.m2/repository/com/github/virtuald/curvesapi/1.06/curvesapi-1.06.jar
[INFO]       Add file: /Users/jan/.m2/repository/xalan/xalan/2.7.2/xalan-2.7.2.jar
[INFO]       Add file: /Users/jan/.m2/repository/xalan/serializer/2.7.2/serializer-2.7.2.jar
[INFO] Clean target and copy resources from source base dir: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/talend_component
[INFO]     Source and target component folder are the same. No cleanup proceeded and no files copied.
[INFO] Read component XML configuration...
[INFO]     XML configuration file: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/talend_component/tFileExcelWorkbookOpen/tFileExcelWorkbookOpen_java.xml sucessfully read
[INFO] Remove previous jars from component...
[INFO]     13 old jars deleted.
[INFO] Copy jars into component...
[INFO]     13 jars copied.
[INFO] Process component XML configuration...
[INFO]     setup imports removing  existing values ...
[INFO]     setup release and version info...
[INFO]     Done.
[INFO] Write back component XML configuration...
[INFO]     XML configuration file: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/talend_component/tFileExcelWorkbookOpen/tFileExcelWorkbookOpen_java.xml successfully written.
[INFO] Check message properties...
[INFO]     Read message properties file: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/talend_component/tFileExcelWorkbookOpen/tFileExcelWorkbookOpen_messages.properties
[INFO] Check JET files from component dir: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/src/main/components/tFileExcelWorkbookOpen
[INFO]     check file: /Users/jan/development/eclipse-workspace-talendcomp/talendcomp_tFileExcel/src/main/components/tFileExcelWorkbookOpen/tFileExcelWorkbookOpen_begin.javajet
[INFO] Copy component files to studio custom component dir: /Users/jan/development/talend_user_components/
[INFO]     20 files copied.
[INFO] Finished.
```

The result e.g. a list of the necessary modules within a Talend component XML configuration.
Example:
```xml
  <CODEGENERATION> 
    <IMPORTS> 
      <IMPORT NAME="jlo-talendcomp-excel" MODULE="jlo-talendcomp-excel-13.5.jar" MVN="mvn:de.jlo.talendcomp/jlo-talendcomp-excel/13.5" REQUIRED="true"/>
      <IMPORT NAME="poi-ooxml" MODULE="poi-ooxml-4.1.2.jar" MVN="mvn:org.apache.poi/poi-ooxml/4.1.2" REQUIRED="true"/>
      <IMPORT NAME="poi" MODULE="poi-4.1.2.jar" MVN="mvn:org.apache.poi/poi/4.1.2" REQUIRED="true"/>
      <IMPORT NAME="commons-codec" MODULE="commons-codec-1.13.jar" MVN="mvn:commons-codec/commons-codec/1.13" REQUIRED="true"/>
      <IMPORT NAME="commons-collections4" MODULE="commons-collections4-4.4.jar" MVN="mvn:org.apache.commons/commons-collections4/4.4" REQUIRED="true"/>
      <IMPORT NAME="commons-math3" MODULE="commons-math3-3.6.1.jar" MVN="mvn:org.apache.commons/commons-math3/3.6.1" REQUIRED="true"/>
      <IMPORT NAME="SparseBitSet" MODULE="SparseBitSet-1.2.jar" MVN="mvn:com.zaxxer/SparseBitSet/1.2" REQUIRED="true"/>
      <IMPORT NAME="poi-ooxml-schemas" MODULE="poi-ooxml-schemas-4.1.2.jar" MVN="mvn:org.apache.poi/poi-ooxml-schemas/4.1.2" REQUIRED="true"/>
      <IMPORT NAME="xmlbeans" MODULE="xmlbeans-3.1.0.jar" MVN="mvn:org.apache.xmlbeans/xmlbeans/3.1.0" REQUIRED="true"/>
      <IMPORT NAME="commons-compress" MODULE="commons-compress-1.19.jar" MVN="mvn:org.apache.commons/commons-compress/1.19" REQUIRED="true"/>
      <IMPORT NAME="curvesapi" MODULE="curvesapi-1.06.jar" MVN="mvn:com.github.virtuald/curvesapi/1.06" REQUIRED="true"/>
      <IMPORT NAME="xalan" MODULE="xalan-2.7.2.jar" MVN="mvn:xalan/xalan/2.7.2" REQUIRED="true"/>
      <IMPORT NAME="serializer" MODULE="serializer-2.7.2.jar" MVN="mvn:xalan/serializer/2.7.2" REQUIRED="true"/>
    </IMPORTS> 
  </CODEGENERATION>  
```

This plugin is available via [Maven Central](https://central.sonatype.com/artifact/de.cimt.talendcomp/cimt-talendcomp-maven-plugin) since 2018-07-20 and update at 2026-12-01
