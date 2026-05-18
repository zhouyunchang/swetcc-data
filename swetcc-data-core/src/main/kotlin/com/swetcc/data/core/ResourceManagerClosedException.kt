package com.swetcc.data.core

public class ResourceManagerClosedException : ResourceException {
    public constructor() : super("Resource manager is already closed.")

    public constructor(message: String) : super(message)
}
