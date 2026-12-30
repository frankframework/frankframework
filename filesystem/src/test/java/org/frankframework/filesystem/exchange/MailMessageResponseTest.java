package org.frankframework.filesystem.exchange;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.frankframework.filesystem.MsalClientAdapter.GraphClient;

class MailMessageResponseTest {

	@DisplayName("Move mail message should return the destination folder as the mail folder of the returned message")
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void assertDestinationReference(boolean move) throws Exception {
		MailFolder source = new MailFolder();
		source.setUrl("https://graph.microsoft.com/v1.0/users/test/mailFolders");
		source.setId("input");

		MailFolder destination = new MailFolder();
		destination.setUrl("https://graph.microsoft.com/v1.0/users/test/mailFolders");
		destination.setId("in-process");

		MailMessage original = new MailMessage(source, "old-id");

		MailMessage result = new MailMessage(null, "new-id");
		result.setParentFolderId(destination.getId());

		MailMessage fetched = new MailMessage(null, "new-id");
		fetched.setParentFolderId(destination.getId());

		GraphClient client = mock(GraphClient.class);
		when(client.execute(any(HttpPost.class), eq(MailMessage.class))).thenReturn(result);
		when(client.execute(any(HttpGet.class), eq(MailMessage.class))).thenReturn(fetched);

		MailMessage returned = move
				? MailMessageResponse.move(client, original, destination)
				: MailMessageResponse.copy(client, original, destination);

		assertAll(
				() -> assertSame(destination, returned.getMailFolder()),
				() -> assertEquals(destination.getUrl() + "/messages/new-id", returned.getUrl()),
				() -> assertNotNull(MailMessageResponse.get(client, returned))
		);
	}
}
