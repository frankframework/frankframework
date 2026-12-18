/*
   Copyright 2026 WeAreFrank!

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
package org.frankframework.core;

import org.apache.commons.lang3.StringUtils;

import org.frankframework.pipes.FixedForwardPipe;
import org.frankframework.stream.Message;

/**
 * Abstract base implementation of interface {@link IWrapperPipe}, implementing common properties and overriding {@link org.frankframework.pipes.AbstractPipe#skipPipe(Message, PipeLineSession)}
 * to apply the logic for {@code onlyIfValue} / {@code unlessValue}.
 */
public abstract class AbstractWrapperPipe extends FixedForwardPipe implements IWrapperPipe {
	private String onlyIfValue;
	private String unlessValue;

	@Override
	public boolean skipPipe(Message input, PipeLineSession session) {
		if (isSkipOnEmptyInput() && Message.isEmpty(input)) {
			log.debug("skip pipe processing: empty input");
			return true;
		}
		if (StringUtils.isNotEmpty(getOnlyIfSessionKey())) {
			String onlyIfActualValue = session.getString(getOnlyIfSessionKey());
			if (onlyIfActualValue==null || StringUtils.isNotEmpty(getOnlyIfValue()) && !getOnlyIfValue().equals(onlyIfActualValue)) {
				log.debug("skip pipe processing: onlyIfSessionKey [{}] value [{}] not found or not equal to value [{}]", getOnlyIfSessionKey(), onlyIfActualValue, getOnlyIfValue());
				return true;
			}
		}
		if (StringUtils.isNotEmpty(getUnlessSessionKey())) {
			String unlessActualValue = session.getString(getUnlessSessionKey());
			if (unlessActualValue!=null && (StringUtils.isEmpty(getUnlessValue()) || getUnlessValue().equals(unlessActualValue))) {
				log.debug("skip pipe processing: unlessSessionKey [{}] value [{}] not found or equal to value [{}]", getUnlessSessionKey(), unlessActualValue, getUnlessValue());
				return true;
			}
		}
		return false;
	}

	@Override
	public String getOnlyIfValue() {
		return onlyIfValue;
	}

	@Override
	public void setOnlyIfValue(String onlyIfValue) {
    	this.onlyIfValue = onlyIfValue;
	}

	@Override
	public String getUnlessValue() {
		return unlessValue;
	}

	@Override
	public void setUnlessValue(String unlessValue) {
		this.unlessValue = unlessValue;
	}
}
