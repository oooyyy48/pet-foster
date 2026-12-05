package com.pawneighbors.foster.common.web;

import java.util.List;

public record PageResult<T>(List<T> items, long total, long page, long pageSize) {
}
