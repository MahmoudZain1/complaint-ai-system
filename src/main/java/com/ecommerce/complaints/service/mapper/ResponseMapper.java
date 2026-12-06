package com.ecommerce.complaints.service.mapper;

import com.ecommerce.complaints.model.entity.ComplaintResponse;
import com.ecommerce.complaints.model.generate.ResponseReviewVTO;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        injectionStrategy = InjectionStrategy.CONSTRUCTOR,
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE,
        unmappedTargetPolicy = ReportingPolicy.IGNORE
)
public abstract class ResponseMapper {

    @Mapping(target = "complaintId", source = "complaint.id")
    @Mapping(target = "complaintSubject", source = "complaint.subject")
    @Mapping(target = "customerName", source = "complaint.customerName")
    @Mapping(target = "priority", source = "complaint.priority")
    public abstract ResponseReviewVTO toReviewVTO(ComplaintResponse response);
}
