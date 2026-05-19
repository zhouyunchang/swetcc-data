package com.swetcc.data.hibernate.api

import org.hibernate.boot.SessionFactoryBuilder

public fun interface HibernateSessionFactoryBuilderCustomizer {
    public fun customize(sessionFactoryBuilder: SessionFactoryBuilder)
}
