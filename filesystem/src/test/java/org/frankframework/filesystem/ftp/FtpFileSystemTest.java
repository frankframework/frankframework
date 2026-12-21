package org.frankframework.filesystem.ftp;

import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import org.frankframework.filesystem.FileSystemTest;
import org.frankframework.filesystem.IFileSystemTestHelper;
import org.frankframework.filesystem.LocalFileSystemTestHelper;
import org.frankframework.testutil.junit.LocalFileServer;
import org.frankframework.testutil.junit.LocalFileServer.FileSystemType;
import org.frankframework.testutil.junit.LocalFileSystemMock;

/**
 * @author Niels Meijer
 */
@Tag("slow")
public class FtpFileSystemTest extends FileSystemTest<FTPFileRef, FtpFileSystem> {

	private static final String USERNAME = "frankframework";
	private static final String PASSWORD = "pass_123";
	private static final String HOST = "localhost";

	private int port = 21;

	@LocalFileSystemMock
	private static LocalFileServer fs;

	@Override
	protected IFileSystemTestHelper getFileSystemTestHelper() {
		return new LocalFileSystemTestHelper(fs.getTestDirectory());
	}

	@BeforeAll
	public static void setUpOnce() throws Exception {
		fs.startServer(FileSystemType.FTP);
	}

	@Override
	@BeforeEach
	public void setUp() throws Exception {
		port = fs.getPort();
		super.setUp();
	}

	@AfterAll
	public static void tearDownOnce() throws Exception {
		if (fs != null) {
			fs.close();
		}
	}

	// This test doesn't work with the FTP STUB, it assumes that writing to a file removes the old file, which the STUB does not do.
	@Test
	@Override
	@SuppressWarnings("java:S2699") // Suppress Sonar warning about missing assertions since we're overriding a method here
	public void writableFileSystemTestTruncateFile() throws Exception {
		assumeFalse("localhost".equals(HOST));
		super.writableFileSystemTestTruncateFile();
	}

	@Override
	public FtpFileSystem createFileSystem() {
		FtpFileSystem fileSystem = new FtpFileSystem();
		fileSystem.setHost(HOST);
		fileSystem.setUsername(USERNAME);
		fileSystem.setPassword(PASSWORD);

		fileSystem.setRemoteDirectory("/home");
		fileSystem.setPort(port);

		return fileSystem;
	}
}
