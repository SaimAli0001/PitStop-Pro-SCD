package com.example.pitstoppro.data.repository;

/** Main-thread callback delivering asynchronous Room repository results safely. */
public interface ResultCallback<T> {
    void onResult(T value);
}
