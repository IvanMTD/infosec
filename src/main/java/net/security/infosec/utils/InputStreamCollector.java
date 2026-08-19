package net.security.infosec.utils;

import org.apache.commons.compress.utils.IOUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

public class InputStreamCollector {
    private final ByteArrayOutputStream targetStream = new ByteArrayOutputStream();

    public InputStreamCollector collectInputStream(InputStream input) {
        try (input) {
            IOUtils.copy(input, targetStream);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return this;
    }

    public InputStream getStream() {
        return new ByteArrayInputStream(targetStream.toByteArray());
    }

    public int size() {
        return targetStream.size();
    }
}
