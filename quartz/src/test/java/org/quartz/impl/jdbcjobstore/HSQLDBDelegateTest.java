/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package org.quartz.impl.jdbcjobstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.sql.ResultSet;

import org.junit.jupiter.api.Test;
import org.quartz.simpl.SimpleClassLoadHelper;
import org.slf4j.LoggerFactory;

public class HSQLDBDelegateTest {

    private static final String BLOB_COLUMN = "BLOB_DATA";

    @Test
    void readsNonEmptyBlobWhenAvailableReportsZero() throws Exception {
        HSQLDBDelegate delegate = createDelegate();
        ResultSet rs = mock(ResultSet.class);
        ZeroAvailableInputStream input = new ZeroAvailableInputStream(serialize("value"));
        when(rs.getBinaryStream(BLOB_COLUMN)).thenReturn(input);

        assertEquals("value", delegate.getObjectFromBlob(rs, BLOB_COLUMN));
        assertTrue(input.isClosed());
    }

    @Test
    void readsNonEmptyBlobFromRegularStream() throws Exception {
        HSQLDBDelegate delegate = createDelegate();
        ResultSet rs = mock(ResultSet.class);
        when(rs.getBinaryStream(BLOB_COLUMN)).thenReturn(new ByteArrayInputStream(serialize("value")));

        assertEquals("value", delegate.getObjectFromBlob(rs, BLOB_COLUMN));
    }

    @Test
    void returnsNullForNullBlob() throws Exception {
        HSQLDBDelegate delegate = createDelegate();
        ResultSet rs = mock(ResultSet.class);
        when(rs.getBinaryStream(BLOB_COLUMN)).thenReturn(null);

        assertNull(delegate.getObjectFromBlob(rs, BLOB_COLUMN));
    }

    @Test
    void returnsNullForEmptyBlobEvenWhenAvailableReportsZero() throws Exception {
        HSQLDBDelegate delegate = createDelegate();
        ResultSet rs = mock(ResultSet.class);
        ZeroAvailableInputStream input = new ZeroAvailableInputStream(new byte[0]);
        when(rs.getBinaryStream(BLOB_COLUMN)).thenReturn(input);

        assertNull(delegate.getObjectFromBlob(rs, BLOB_COLUMN));
        assertTrue(input.isClosed());
    }

    private static HSQLDBDelegate createDelegate() throws Exception {
        HSQLDBDelegate delegate = new HSQLDBDelegate();
        delegate.initialize(LoggerFactory.getLogger(HSQLDBDelegateTest.class), "QRTZ_", "TESTSCHED",
                "INSTANCE", new SimpleClassLoadHelper(), false, "");
        return delegate;
    }

    private static byte[] serialize(Object value) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(value);
        }
        return baos.toByteArray();
    }

    private static final class ZeroAvailableInputStream extends ByteArrayInputStream {
        private boolean closed;

        private ZeroAvailableInputStream(byte[] bytes) {
            super(bytes);
        }

        @Override
        public int available() {
            return 0;
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }

        private boolean isClosed() {
            return closed;
        }
    }
}
