/*
 * Copyright 2016 - Fabio "MrWHO" Torchetti
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.wedjaa.ansible.vault.crypto.decoders.implementation;

import java.io.IOException;
import java.util.Arrays;

import de.rtner.security.auth.spi.PBKDF2Engine;
import de.rtner.security.auth.spi.PBKDF2Parameters;
import lombok.Getter;

import org.frankframework.util.UUIDUtil;

public class EncryptionKeychain {
	private static final String CHAR_ENCODING = "UTF-8";

	private final String password;
	private final int keyLength;
	private final int ivLength;
	private final int iterations;
	private final String algorithm;

	@Getter
	private byte[] encryptionKey;

	@Getter
	private byte[] hmacKey;

	@Getter
	private byte[] iv;

	@Getter
	private final byte[] salt;

	public EncryptionKeychain(byte[] salt, String password, int keyLength, int ivLength, int iterations, String algorithm) {
		this.password = password;
		this.salt = salt;
		this.keyLength = keyLength;
		this.ivLength = ivLength;
		this.iterations = iterations;
		this.algorithm = algorithm;
	}

	public EncryptionKeychain(int saltLength, String password, int keyLength, int ivLength, int iterations, String algorithm) {
		this.password = password;
		this.salt = generateSalt(saltLength);
		this.keyLength = keyLength;
		this.ivLength = ivLength;
		this.iterations = iterations;
		this.algorithm = algorithm;
	}

	private byte[] createRawKey() throws IOException {
		try {
			PBKDF2Parameters params = new PBKDF2Parameters(algorithm, CHAR_ENCODING, salt, iterations);
			int calculatedKeyLength = ivLength + 2 * this.keyLength;
			PBKDF2Engine pbkdf2Engine = new PBKDF2Engine(params);
			return pbkdf2Engine.deriveKey(password, calculatedKeyLength);
		} catch (Exception ex) {
			throw new IOException("Cryptofailure: " + ex.getMessage());
		}
	}

	public void createKeys() throws IOException {
		byte[] rawKeys = createRawKey();
		this.encryptionKey = generateEncryptionKey(rawKeys);
		this.hmacKey = generateHMACKey(rawKeys);
		this.iv = generateIV(rawKeys);
	}

	private byte[] generateEncryptionKey(byte[] keys) {
		return Arrays.copyOfRange(keys, 0, keyLength);
	}

	private byte[] generateHMACKey(byte[] keys) {
		return Arrays.copyOfRange(keys, keyLength, keyLength * 2);
	}

	private byte[] generateIV(byte[] keys) {
		return Arrays.copyOfRange(keys, keyLength * 2, keyLength * 2 + ivLength);
	}

	private byte[] generateSalt(int length) {
		byte[] newSalt = new byte[length];
		UUIDUtil.RANDOM.nextBytes(newSalt);

		return newSalt;
	}
}
