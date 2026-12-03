package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.CategoryIntakeFieldResponse;
import com.nexjob.platform.dto.response.CategoryResponse;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.CategoryIntakeField;
import org.mapstruct.Mapper;
import org.mapstruct.NullValueMappingStrategy;

import java.util.List;

@Mapper(
        componentModel = "spring",
        nullValueIterableMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT
)
public interface CategoryMapper {
    CategoryResponse toResponse(Category c);
    CategoryIntakeFieldResponse toIntakeFieldResponse(CategoryIntakeField f);
    List<CategoryIntakeFieldResponse> toIntakeFieldResponses(List<CategoryIntakeField> fields);
}
