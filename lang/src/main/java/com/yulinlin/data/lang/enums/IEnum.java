package com.yulinlin.data.lang.enums;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;


public interface IEnum<E> {
    String getLabel();

    E getValue();

}
