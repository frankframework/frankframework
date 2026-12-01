/*
   Copyright 2025-2026 WeAreFrank!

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
package org.frankframework.pipes;


import org.apache.camel.Exchange;

import org.frankframework.CamelUtils;
import org.frankframework.configuration.ConfigurationException;
import org.frankframework.core.PipeLineSession;
import org.frankframework.core.PipeRunException;
import org.frankframework.core.PipeRunResult;
import org.frankframework.stream.Message;

import org.jspecify.annotations.NonNull;


public class CamelEndpointPipe extends AbstractCamelPipe {
	private String endpointUri;

	@Override
	public void configure() throws ConfigurationException {
		super.configure();

		endpoint = camelContext.getEndpoint(endpointUri);
	}

	@Override
	public @NonNull PipeRunResult doPipe(@NonNull Message message, @NonNull PipeLineSession session) throws PipeRunException {
		try {
			Exchange exchange = createExchangeFromSession(session);

			setupExchangeInMessage(exchange, message);

			Exchange responseExchange = producerTemplate.send(endpoint, exchange);

			return new PipeRunResult(
				getSuccessForward(), CamelUtils.frankMessageFromCamelExchange(responseExchange)
			);
		} catch (Exception e) {
			throw new PipeRunException(this, "something went wrong relaying message to Camel", e);
		}
	}

	/**
	 * The endpoint in Camel to send messages to.
	 */
	public void setEndpointUri(String endpointUri) {
		this.endpointUri = endpointUri;
	}
}
