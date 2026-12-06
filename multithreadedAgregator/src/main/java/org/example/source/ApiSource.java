package org.example.source;

import org.example.model.CommonModel;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public interface ApiSource {
    String getSourceName();
    List<CommonModel> fetchData(Map<String, String> customParams) throws IOException;
}