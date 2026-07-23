package com.wordbuddy.shared.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 分页结果包装。
 *
 * @param <T> 列表元素类型
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页码，从 1 开始。 */
    private long pageNum;
    /** 每页大小。 */
    private long pageSize;
    /** 总记录数。 */
    private long total;
    /** 总页数。 */
    private long pages;
    /** 当前页数据。 */
    private List<T> list;

    public static <T> PageResult<T> empty(long pageNum, long pageSize) {
        return new PageResult<>(pageNum, pageSize, 0L, 0L, Collections.emptyList());
    }

    public static <T> PageResult<T> of(long pageNum, long pageSize, long total, List<T> list) {
        long pages = pageSize <= 0 ? 0L : (total + pageSize - 1) / pageSize;
        return new PageResult<>(pageNum, pageSize, total, pages, list == null ? Collections.emptyList() : list);
    }
}
