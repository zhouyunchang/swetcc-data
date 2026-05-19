package com.swetcc.data.hibernate.tx

import com.swetcc.data.hibernate.api.HibernateMappingException

public class HibernateTxScopeUnavailableException(
    message: String,
) : HibernateMappingException(message)
