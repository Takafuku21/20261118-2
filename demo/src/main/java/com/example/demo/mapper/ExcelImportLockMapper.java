package com.example.demo.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ExcelImportLockMapper {
	@Select("SELECT id FROM users WHERE id = #{id} FOR UPDATE")
	Long lockUser(@Param("id") Long id);
}
