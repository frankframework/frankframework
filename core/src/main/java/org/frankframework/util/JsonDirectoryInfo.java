/*
   Copyright 2020-2024 WeAreFrank!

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
package org.frankframework.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.Predicate;

import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonStructure;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;

public class JsonDirectoryInfo {
	private final Path directory;
	private final String wildcard;
	private final boolean showDirectories;
	private final int maxItems;
	private int totalFilesAndFoldersFound;
	private final Predicate<String> isUserInRole;

	public JsonDirectoryInfo(Path directory, String wildcard, boolean showDirectories, int maxItems) throws IOException {
		this(directory, wildcard, showDirectories, maxItems, e -> true);
	}

	public JsonDirectoryInfo(Path directory, String wildcard, boolean showDirectories, int maxItems, Predicate<String> isUserInRole) throws IOException {
		if(!Files.exists(directory) || !Files.isDirectory(directory)) {
			throw new IOException("path ["+directory.toAbsolutePath()+"] does not exist or is not a valid directory");
		}

		this.directory = directory;
		this.wildcard = StringUtils.isEmpty(wildcard) ? "*.*" : wildcard;
		this.showDirectories = showDirectories;
		this.maxItems = Math.max(-1, maxItems);
		this.isUserInRole = isUserInRole;
	}

	private JsonObjectBuilder fileInfo(Path file) {
		return fileInfo(file, file.getFileName().toString());
	}

	private JsonObjectBuilder fileInfo(Path file, String displayName) {
		JsonObjectBuilder fileInfo = Json.createObjectBuilder();

		fileInfo.add("name", displayName);
		fileInfo.add("path", normalizePath(file));

		try {
			fileInfo.add("lastModified", Files.getLastModifiedTime(file).toMillis());
		} catch (IOException e) {
			fileInfo.add("lastModified", "unknown");
		}

		if(Files.isDirectory(file)) {
			fileInfo.add("type", "directory");
		} else {
			fileInfo.add("type", "file");
			try {
				long fileSize = Files.size(file);
				fileInfo.add("size", fileSize);
				fileInfo.add("sizeDisplay", Misc.toFileSize(fileSize, true));
			} catch (IOException e) {
				fileInfo.add("size", -1);
				fileInfo.add("sizeDisplay", "unknown");
			}
		}

		return fileInfo;
	}

	private String normalizePath(Path file) {
		return FilenameUtils.normalize(file.normalize().toString(), true); // Do not use canonical path which causes access permission problem for mounted directories
	}

	private JsonStructure getFileList() {
		JsonArrayBuilder fileInfoList = Json.createArrayBuilder();

		WildCardFilter filter = new WildCardFilter(wildcard);

		// Once we've made the WildCardFilter path compatible, this should be a simple:
		// Files.list(directory).sorted(new PathComparator()).toList();
		File[] files = directory.toFile().listFiles(filter);
		if (files != null) {
			Arrays.sort(files, new FileNameComparator());
		}

		this.totalFilesAndFoldersFound = files == null ? 0 : files.length;
		int count = totalFilesAndFoldersFound;

		if (maxItems >= 0 && count > maxItems) {
			count = maxItems;
		}
		if (showDirectories) {
			Path parent = directory.getParent();
			if (parent != null && isUserInRole.test(normalizePath(parent))) {
				fileInfoList.add(fileInfo(parent, ".."));
			}
		}
		for (int i = 0; i < count; i++) {
			Path file = files[i].toPath();
			if ((Files.isDirectory(file) && !showDirectories) || !isUserInRole.test(normalizePath(file))) {
				continue;
			}

			fileInfoList.add(fileInfo(file));
		}

		return fileInfoList.build();
	}

	public JsonStructure toJson() {
		JsonObjectBuilder root = Json.createObjectBuilder();
		JsonStructure list = getFileList();
		root.add("count", totalFilesAndFoldersFound);
		root.add("list", list);
		root.add("directory", normalizePath(directory));
		root.add("wildcard", wildcard);

		return root.build();
	}
}
