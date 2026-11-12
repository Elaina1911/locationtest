package com.larksuite.framework.callback;import com.larksuite.framework.callback.Entity.ErrorResult;public interface IGetDataCallback<T>{void onSuccess(T value);void onError(ErrorResult error);}
