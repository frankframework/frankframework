/*
   Copyright 2021, 2026 WeAreFrank!

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package org.frankframework.larva;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.stream.Stream;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.io.IoBuilder;
import org.apache.tools.ant.DefaultLogger;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.ProjectHelper;
import org.apache.tools.ant.helper.ProjectHelperImpl;
import org.springframework.context.ApplicationContext;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

import org.frankframework.configuration.ConfigurationException;
import org.frankframework.core.FrankElement;
import org.frankframework.core.IConfigurable;
import org.frankframework.core.SenderException;
import org.frankframework.core.TimeoutException;
import org.frankframework.stream.Message;
import org.frankframework.util.AppConstants;
import org.frankframework.util.ClassLoaderUtils;
import org.frankframework.util.Dir2Xml;

/**
 * File sender for the Test Tool.
 *
 * @author Jaco de Groot
 */
@Log4j2
public class FileSender implements IConfigurable, FrankElement {
	private final @Getter ClassLoader configurationClassLoader = Thread.currentThread().getContextClassLoader();
	private @Getter @Setter ApplicationContext applicationContext;
	private @Getter @Setter String name;

	private String filename;
	private File file;
	private String encoding = "UTF-8";
	private boolean checkDelete = true;
	private long timeout = 3000;
	private long interval = 100;
	private boolean overwrite = false;
	private boolean deletePath = false;
	private boolean createPath = false;
	private boolean runAnt = false;

	@Override
	public void configure() throws ConfigurationException {
		URL fileUrl = ClassLoaderUtils.getResourceURL(this, filename);
		if (fileUrl != null) {
			// Hey we found the file in the test classpath!
			try {
				file = new File(fileUrl.toURI());
			} catch (URISyntaxException e) {
				throw new ConfigurationException("Could not find scenario root directory", e);
			}
		} else {
			// It's most likely an absolute path, not on the larva classpath.
			file = new File(filename);
			if (!file.isAbsolute()) {
				throw new ConfigurationException("relative path provided");
			}
		}
	}

	/**
	 * Send the message to the specified file. After writing the message to
	 * file, this method will check if the file is deleted by another party
	 * (detect reading of the file).
	 *
	 * @param message  the message to write to file
	 */
	public void sendMessage(Message message) throws TimeoutException, SenderException {
		if (runAnt) {
			runAntScript();
		} else {
			if (deletePath) {
				if (file.exists()) {
					try {
						recursiveDelete(file.toPath());
					} catch (IOException e) {
						throw new SenderException("could not delete path [" + file + "]", e);
					}
				}
			} else if (createPath) {
				if (file.exists()) {
					throw new SenderException("Path '" + file + "' already exists.");
				}
				createDirectories(file);
			} else {
				if (!overwrite && file.exists()) {
					throw new SenderException("File '" + file + "' already exists.");
				}
				String pathname = file.getParent();
				File path = new File(pathname);
				if (!path.exists()) {
					createDirectories(path);
				}

				try (FileOutputStream fileOutputStream = new FileOutputStream(file);
					 InputStream inputStream = message.asInputStream(encoding)) {
					inputStream.transferTo(fileOutputStream);
				} catch (Exception e) {
					throw new SenderException("Exception writing file '" + filename + "': " + e.getMessage(), e);
				}
				long startTime = System.currentTimeMillis();
				while (checkDelete && file.exists() && System.currentTimeMillis() < startTime + timeout) {
					try {
						// noinspection BusyWait
						Thread.sleep(interval);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						throw new SenderException("Exception waiting for deletion of file '" + filename + "': " + e.getMessage(), e);
					}
				}
				if (checkDelete && file.exists()) {
					throw new TimeoutException("Time out waiting for deletion of file '" + filename + "'.");
				}
			}
		}
	}

	private void createDirectories(File path) throws SenderException {
		try {
			Files.createDirectories(path.toPath());
		} catch (IOException e) {
			throw new SenderException(e);
		}
	}

	public Message getMessage() {
		Dir2Xml dx=new Dir2Xml();
		dx.setPath(file.getAbsolutePath());
		return new Message(dx.getRecursiveDirList());
	}

	private void runAntScript() {
		PrintStream errorStream = IoBuilder.forLogger(log).setLevel(Level.INFO).buildPrintStream();
		PrintStream outputStream = IoBuilder.forLogger(log).setLevel(Level.ERROR).buildPrintStream();

		try (errorStream; outputStream) {
			Project ant = new Project();

			// Set ANT logger
			DefaultLogger consoleLogger = new DefaultLogger();
			consoleLogger.setErrorPrintStream(errorStream);
			consoleLogger.setOutputPrintStream(outputStream);
			consoleLogger.setMessageOutputLevel(Project.MSG_INFO);
			ant.addBuildListener(consoleLogger);

			// Iterate over AppConstants and add them as properties
			AppConstants appConstants = AppConstants.getInstance();
			@SuppressWarnings("unchecked")
			Enumeration<String> enums = (Enumeration<String>) appConstants.propertyNames();
			while (enums.hasMoreElements()) {
				String key = enums.nextElement();
				ant.setProperty(key, appConstants.getProperty(key));
			}
			ant.init();

			ProjectHelper helper = new ProjectHelperImpl();
			helper.parse(ant, file);
			ant.executeTarget(ant.getDefaultTarget());
		}
	}

	private void recursiveDelete(Path path) throws IOException {
		try (Stream<Path> paths = Files.walk(path)) {
			// Delete the deepest entries first so directories are empty when they are deleted.
			for (Path entry : paths.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(entry);
			}
		}
	}

	/**
	 * Set the filename to write the message to.
	 */
	public void setFilename(String filename) {
		this.filename = filename;
	}

	/**
	 * Set the encoding to use when writing the file.
	 */
	public void setEncoding(String encoding) {
		this.encoding = encoding;
	}

	/**
	 * Set check delete.
	 */
	public void setCheckDelete(boolean checkDelete) {
		this.checkDelete = checkDelete;
	}

	/**
	 * Set the time out in milliseconds waiting for deletion of the file.
	 */
	public void setTimeout(long timeout) {
		this.timeout = timeout;
	}

	/**
	 * Set the interval time in milliseconds between checks for file deletion.
	 */
	public void setInterval(long interval) {
		this.interval = interval;
	}

	/**
	 * Set the overwrite file.
	 */
	public void setOverwrite(boolean overwrite) {
		this.overwrite = overwrite;
	}

	public void setDeletePath(boolean deletePath) {
		this.deletePath = deletePath;
	}

	public void setCreatePath(boolean createPath) {
		this.createPath = createPath;
	}

	public void setRunAnt(boolean runAnt) {
		this.runAnt = runAnt;
	}

}
