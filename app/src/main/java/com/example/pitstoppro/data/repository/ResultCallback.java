package com.example.pitstoppro.data.repository;

/** Main-thread callback delivering asynchronous Room repository results safely. */
public interface ResultCallback<T> {
    /**
     * Delivers the completed asynchronous repository result.
     *
     * @param value result produced by the asynchronous operation
     */
    void onResult(T value);
}
