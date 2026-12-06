package org.example.storage;

import org.example.model.CommonModel;

import java.io.IOException;
import java.util.List;

public interface Storage {
    void save(List<CommonModel> data, String filename, boolean append) throws IOException;
    List<CommonModel> read(String filename) throws IOException;
}