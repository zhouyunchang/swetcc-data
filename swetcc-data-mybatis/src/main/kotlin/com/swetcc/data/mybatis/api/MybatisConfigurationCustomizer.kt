package com.swetcc.data.mybatis.api

import org.apache.ibatis.session.Configuration

public fun interface MybatisConfigurationCustomizer {
    public fun customize(configuration: Configuration)
}
