package org.frankframework.filesystem.ftp;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;

import org.frankframework.filesystem.IFileSystemTestHelper;
import org.frankframework.filesystem.LocalFileSystemTestHelper;
import org.frankframework.filesystem.WritableFileSystemListenerTest;
import org.frankframework.receivers.FtpFileSystemListener;
import org.frankframework.testutil.junit.LocalFileServer;
import org.frankframework.testutil.junit.LocalFileSystemMock;

@Tag("slow")
public class FtpFileSystemListenerTest extends WritableFileSystemListenerTest<FTPFileRef, FtpFileSystem> {

	private static final String USERNAME = "frankframework";
	private static final String PASSWORD = "pass_123";
	private static final String HOST = "localhost";

	@LocalFileSystemMock
	private static LocalFileServer fs;
	private final String remoteDirectory = "/home";
	private int port = 21;

	@BeforeAll
	public static void setUpOnce() throws Exception {
		fs.startServer(LocalFileServer.FileSystemType.FTP);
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

	@Override
	public FtpFileSystemListener createFileSystemListener() {
		FtpFileSystemListener listener = new FtpFileSystemListener();
		listener.setHost(HOST);
		listener.setUsername(USERNAME);
		listener.setPassword(PASSWORD);
		listener.setRemoteDirectory(remoteDirectory);
		listener.setPort(port);

		return listener;
	}

	@Override
	protected IFileSystemTestHelper getFileSystemTestHelper() {
		return new LocalFileSystemTestHelper(fs.getTestDirectory());
	}
}
