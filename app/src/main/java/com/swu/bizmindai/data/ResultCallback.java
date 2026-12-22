package com.swu.bizmindai.data;

/** Callback sederhana untuk operasi Firebase yang berjalan asinkron. */
public interface ResultCallback<T> {
    void onSuccess(T result);

    void onError(String message);
}
