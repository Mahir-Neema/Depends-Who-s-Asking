package com.securerag.query;

import java.util.List;

public record QueryResult(String answer, List<Source> sources, QueryDebug debug) {
}
