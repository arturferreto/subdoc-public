export interface paths {
    "/v1/health": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getHealth"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/session": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["startSession"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getMe"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/me/terms-acceptance": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["acceptTerms"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/me/devices/{installation_id}": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                installation_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put: operations["registerDevice"];
        post?: never;
        delete: operations["unregisterDevice"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/me/achievements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getMyAchievements"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/me/achievements/celebrated": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["markAchievementsCelebrated"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/users": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createUser"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/users/{user_id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateUser"];
        trace?: never;
    };
    "/v1/users/{user_id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        get: operations["getUserDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/users/{user_id}/reset-access": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resetUserAccess"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/courses": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createCourse"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/courses/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateCourse"];
        trace?: never;
    };
    "/v1/classes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createClass"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/classes/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateClass"];
        trace?: never;
    };
    "/v1/subjects": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createSubject"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/subjects/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateSubject"];
        trace?: never;
    };
    "/v1/subject-offerings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createSubjectOffering"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/subject-offerings/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateSubjectOffering"];
        trace?: never;
    };
    "/v1/time-slots": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createTimeSlot"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/time-slots/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateTimeSlot"];
        trace?: never;
    };
    "/v1/teaching-schedules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createTeachingSchedule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/teaching-schedules/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateTeachingSchedule"];
        trace?: never;
    };
    "/v1/academic-terms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createAcademicTerm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/academic-terms/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateAcademicTerm"];
        trace?: never;
    };
    "/v1/calendar-events": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createCalendarEvent"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/calendar-events/{id}": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateCalendarEvent"];
        trace?: never;
    };
    "/v1/courses/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getCourseDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/classes/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getClassDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/subjects/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getSubjectDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/subject-offerings/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getSubjectOfferingDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/time-slots/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getTimeSlotDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/teaching-schedules/{id}/deactivation-impact": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getTeachingScheduleDeactivationImpact"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/teachers/{teacher_id}/schedule-occurrences": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listTeacherScheduleOccurrences"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["searchSubstitutions"];
        put?: never;
        post: operations["createSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/candidates": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["listSubstituteCandidates"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/validate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["validateSubstitutionDraft"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get: operations["getSubstitution"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["updateSubstitution"];
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/substitute": {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put: operations["changeSubstitute"];
        post?: never;
        delete: operations["removeSubstitute"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/justification": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put: operations["updateJustification"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["acceptSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/volunteer": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["volunteerForSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/decline": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["declineSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/withdraw": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["withdrawSubstitute"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancelSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/substitutions/{substitution_id}/reopen": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reopenSubstitution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/leaves": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createLeave"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/leaves/{leave_id}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["acceptLeaveLessons"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/leaves/{leave_id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancelLeave"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/leaves/{leave_id}/justification": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        get?: never;
        put: operations["updateLeaveJustification"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/notifications/read-all": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["markAllNotificationsRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/dashboard": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getDashboard"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/dashboard/pending": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getDashboardPending"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/exports/substitutions/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getExportSummary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/exports/substitutions.csv": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exportSubstitutionsCsv"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/imports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["startImport"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/imports/{import_id}": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["getImport"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/imports/{import_id}/rows": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        get: operations["listImportRows"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/imports/{import_id}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirmImport"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/v1/import-templates/{import_type}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getImportTemplate"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/internal/jobs/tick": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["runTick"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/internal/jobs/daily-reminder": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["runDailyReminder"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        HealthStatus: {
            status: "UP" | "DOWN";
            version: string;
            time: string;
            firestore: "UP" | "DOWN";
        };
        Problem: {
            type: string;
            title: string;
            status: number;
            detail?: string;
            instance?: string;
            code: components["schemas"]["ProblemCode"];
            trace_id?: components["schemas"]["ResourceId"];
        };
        ValidationProblem: components["schemas"]["Problem"] & {
            errors: components["schemas"]["FieldError"][];
        };
        ConflictProblem: components["schemas"]["Problem"] & {
            conflicts?: components["schemas"]["Conflict"][];
            current_status?: components["schemas"]["SubstitutionStatus"];
        };
        RuleProblem: components["schemas"]["Problem"] & {
            errors?: components["schemas"]["FieldError"][];
        };
        TeachingScheduleConflictProblem: components["schemas"]["Problem"] & {
            conflicts?: components["schemas"]["TeachingScheduleConflictItem"][];
        };
        TeachingScheduleConflictItem: {
            side: "TEACHER" | "CLASS";
            conflicting_teaching_schedule_id?: components["schemas"]["ResourceId"];
            teacher_id?: components["schemas"]["ResourceId"];
            teacher_name?: string;
            class_id?: components["schemas"]["ResourceId"];
            class_name?: string;
            subject_name?: string;
            weekday: components["schemas"]["Weekday"];
            time_slot_name?: string;
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            valid_from?: string | null;
            valid_until?: string | null;
        };
        FieldError: {
            field: string;
            code: "REQUIRED" | "MAX_LENGTH" | "INVALID_FORMAT" | "INVALID_VALUE" | "UNKNOWN_FIELD" | "DUPLICATE_TIME_SLOT" | "ACTIVITY_DECLARATION_REQUIRED" | "INVALID_EMAIL_DOMAIN" | "START_NOT_BEFORE_END" | "DATE_IN_PAST" | "NON_SCHOOL_DAY" | "LESSON_NOT_IN_REQUESTER_SCHEDULE" | "REQUESTER_NOT_ELIGIBLE" | "SUBSTITUTE_NOT_ELIGIBLE" | "SWAP_DIFFERENT_CLASS" | "SWAP_LESSON_NOT_IN_SCHEDULE" | "SWAP_DATE_TOO_FAR" | "SWAP_TOO_MANY_TIME_SLOTS" | "SWAP_DATE_BEFORE_ORIGINAL" | "SWAP_OVERLAPS_ORIGINAL" | "SCHOOL_SATURDAY_NOT_SATURDAY" | "TERM_DATES_INVALID";
            message: string;
        };
        Conflict: {
            code: components["schemas"]["ConflictCode"];
            side: "MAIN" | "SWAP";
            message: string;
            date?: string;
            time_slot_id?: string | null;
            time_slot_name?: string | null;
            start_time?: components["schemas"]["LocalTime"];
            end_time?: components["schemas"]["LocalTime"];
            teacher_id?: string | null;
            teacher_name?: string | null;
            class_id?: string | null;
            class_name?: string | null;
            subject_name?: string | null;
            conflicting_substitution_id?: string | null;
        };
        ProblemCode: "VALIDATION_ERROR" | "UNAUTHENTICATED" | "EMAIL_DOMAIN_NOT_ALLOWED" | "USER_NOT_AUTHORIZED" | "USER_INACTIVE" | "FORBIDDEN" | "FORBIDDEN_REQUESTER" | "JUSTIFICATION_OWNER_ONLY" | "SUBSTITUTION_COMPLETED" | "NOT_DESIGNATED_SUBSTITUTE" | "NOT_FOUND" | "SCHEDULE_CONFLICT" | "INVALID_STATUS_TRANSITION" | "LAST_ADMIN" | "EMAIL_ALREADY_AUTHORIZED" | "ACCOUNT_LINK_CONFLICT" | "DUPLICATE_RESOURCE" | "INACTIVE_REFERENCE" | "VERSION_MISMATCH" | "IDEMPOTENCY_KEY_REUSED" | "APP_VERSION_UNSUPPORTED" | "PRECONDITION_REQUIRED" | "RATE_LIMITED" | "PAYLOAD_TOO_LARGE" | "INTERNAL_ERROR" | "SERVICE_UNAVAILABLE" | "DATE_IN_PAST" | "NON_SCHOOL_DAY" | "LESSON_NOT_IN_REQUESTER_SCHEDULE" | "REQUESTER_NOT_ELIGIBLE" | "SUBSTITUTE_NOT_ELIGIBLE" | "SWAP_RULE_VIOLATION" | "ACADEMIC_TERM_NOT_CONFIGURED" | "TEACHING_SCHEDULE_CONFLICT" | "ACADEMIC_TERM_CONFLICT" | "IMPORT_HAS_ERRORS" | "DEPENDENT_SUBSTITUTION_EXISTS" | "WITHDRAWAL_DEADLINE_PASSED";
        ResourceId: string;
        LocalDate: string;
        LocalTime: string;
        Justification: string;
        Reason: string;
        Role: "TEACHER" | "ADMIN";
        SubstitutionStatus: "PENDING_SUBSTITUTE" | "WAITING_CONFIRMATION" | "CONFIRMED" | "COMPLETED" | "CANCELLED";
        SubstitutionType: "CLASS_SWAP" | "ACTIVITY_APPLICATION";
        Shift: "MORNING" | "AFTERNOON" | "EVENING";
        Weekday: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";
        DevicePlatform: "ANDROID" | "IOS";
        NotificationType: "SUBSTITUTE_REQUESTED" | "SUBSTITUTE_ACCEPTED" | "SUBSTITUTE_DECLINED" | "SUBSTITUTION_UPDATED" | "SUBSTITUTION_CANCELLED" | "DAILY_REMINDER" | "ADMIN_NEW_SUBSTITUTION" | "ADMIN_PENDING_SUBSTITUTE" | "SUBSTITUTE_WITHDRAWN" | "SUBSTITUTION_REOPENED" | "SUBSTITUTE_REMOVED" | "REVIEW_REQUIRED" | "SUBSTITUTION_AUTO_CANCELLED" | "SUBSTITUTION_CREATED_FOR_YOU" | "ACTED_ON_YOUR_BEHALF" | "ACHIEVEMENT_UNLOCKED" | "LEVEL_UP" | "SUBSTITUTE_NEEDED" | "SUBSTITUTE_VOLUNTEERED" | "SUBSTITUTION_STARTING_SOON";
        Notification: {
            user_id: components["schemas"]["ResourceId"];
            substitution_id: components["schemas"]["ResourceId"];
            type: components["schemas"]["NotificationType"];
            title: string;
            message: string;
            is_read: boolean;
            read_at: string | null;
            created_at: string;
            expires_at: string;
            achievement_code?: components["schemas"]["AchievementCode"] | null;
            leave_id?: string | null;
        };
        PushData: {
            notification_id: components["schemas"]["ResourceId"];
            substitution_id: components["schemas"]["ResourceId"];
            type: components["schemas"]["NotificationType"];
            recipient_id: components["schemas"]["ResourceId"];
            achievement_code?: components["schemas"]["AchievementCode"];
            leave_id?: components["schemas"]["ResourceId"];
        };
        AchievementCode: "FIRST_SUBSTITUTION" | "FIRST_SWAP" | "LEVEL_BRONZE" | "LEVEL_SILVER" | "LEVEL_GOLD" | "LEVEL_DIAMOND" | "LIFESAVER" | "LAST_MINUTE" | "QUICK_RESPONSE" | "SUPPORT_NETWORK" | "MULTI_COURSE" | "ALL_SHIFTS" | "SATURDAY_CLASS" | "PLANNER";
        AchievementLevel: "BRONZE" | "SILVER" | "GOLD" | "DIAMOND";
        Achievements: {
            total_periods: number;
            level: components["schemas"]["AchievementLevel"] | null;
            levels: components["schemas"]["AchievementLevelThreshold"][];
            achievements: components["schemas"]["Achievement"][];
        };
        AchievementLevelThreshold: {
            level: components["schemas"]["AchievementLevel"];
            min_periods: number;
        };
        Achievement: {
            code: components["schemas"]["AchievementCode"];
            unlocked_at: string | null;
            progress: components["schemas"]["AchievementProgress"] | null;
            shifts_done: components["schemas"]["Shift"][] | null;
            unlocked_by: components["schemas"]["UnlockingLesson"] | null;
            celebrated: boolean;
            from_history: boolean;
        };
        AchievementProgress: {
            current: number;
            target: number;
        };
        UnlockingLesson: {
            substitution_id: components["schemas"]["ResourceId"];
            date: string;
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            subject_name: string;
            class_name: string;
        };
        CelebratedAchievementsRequest: {
            codes: components["schemas"]["AchievementCode"][];
        };
        ConflictCode: "REQUESTER_IS_SUBSTITUTE" | "REQUESTER_SCHEDULE_CONFLICT" | "SUBSTITUTE_SCHEDULE_CONFLICT" | "SUBSTITUTE_REGULAR_CLASS_CONFLICT" | "CLASS_SCHEDULE_CONFLICT" | "DUPLICATE_SUBSTITUTION" | "DEPENDENT_SUBSTITUTION";
        ImportType: "USERS" | "COURSES" | "SUBJECTS" | "TIME_SLOTS" | "ACADEMIC_CALENDAR" | "CLASSES" | "SUBJECT_OFFERINGS" | "TEACHING_SCHEDULES" | "LEGACY_SUBSTITUTIONS";
        CalendarEventType: "HOLIDAY" | "RECESS" | "SCHOOL_SATURDAY";
        ReviewReasonCode: "REQUESTER_IS_SUBSTITUTE" | "REQUESTER_SCHEDULE_CONFLICT" | "SUBSTITUTE_SCHEDULE_CONFLICT" | "SUBSTITUTE_REGULAR_CLASS_CONFLICT" | "CLASS_SCHEDULE_CONFLICT" | "DUPLICATE_SUBSTITUTION" | "LESSON_NOT_IN_REQUESTER_SCHEDULE" | "SWAP_LESSON_NOT_IN_SCHEDULE" | "NON_SCHOOL_DAY" | "INACTIVE_REFERENCE" | "DEPENDENCY_LOST" | "PARTICIPANT_DEACTIVATED";
        Me: {
            id: components["schemas"]["ResourceId"];
            name: string;
            email: string;
            role: components["schemas"]["Role"];
            is_active: boolean;
            photo_url?: string | null;
            can_substitute?: boolean;
            has_schedule?: boolean;
            terms_acceptance?: components["schemas"]["TermsAcceptance"] | null;
        };
        TermsAcceptance: {
            version: components["schemas"]["TermsVersion"];
            accepted_at: string;
        };
        TermsAcceptanceRequest: {
            version: components["schemas"]["TermsVersion"];
        };
        TermsVersion: string;
        UserDeactivationImpact: {
            requester_open_count: number;
            requester_past_kept_count: number;
            substitute_open_count: number;
            substitute_past_kept_count: number;
            dependents_flagged_count: number;
        };
        DeviceRequest: {
            fcm_token: string;
            platform: components["schemas"]["DevicePlatform"];
            app_version?: string;
        };
        User: {
            id: components["schemas"]["ResourceId"];
            name: string;
            email: string;
            role: components["schemas"]["Role"];
            is_active: boolean;
            photo_url?: string | null;
            created_by_id?: string | null;
            created_at: string;
            updated_at: string;
            last_login_at?: string | null;
            version?: number;
        };
        CreateUserRequest: {
            name: string;
            email: string;
            role: components["schemas"]["Role"];
            is_active: boolean;
        };
        UpdateUserRequest: {
            name?: string;
            role?: components["schemas"]["Role"];
            is_active?: boolean;
        };
        AuditFields: {
            is_active: boolean;
            created_at: string;
            updated_at: string;
            version: number;
        };
        ActivePatch: {
            is_active: boolean;
        };
        CourseInput: {
            name: string;
            acronym: string;
        };
        CoursePatch: {
            name?: string;
            acronym?: string;
            is_active?: boolean;
        };
        Course: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            name: string;
            acronym: string;
        };
        ClassInput: {
            course_id: components["schemas"]["ResourceId"];
            name: string;
            year: number;
            semester?: 1 | 2 | null;
        };
        ClassPatch: {
            name?: string;
            year?: number;
            semester?: 1 | 2 | null;
            is_active?: boolean;
        };
        SchoolClass: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            course_id: components["schemas"]["ResourceId"];
            course_name: string;
            name: string;
            year: number;
            semester?: number | null;
        };
        SubjectInput: {
            name: string;
        };
        SubjectPatch: {
            name?: string;
            is_active?: boolean;
        };
        Subject: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            name: string;
        };
        SubjectOfferingInput: {
            class_id: components["schemas"]["ResourceId"];
            subject_id: components["schemas"]["ResourceId"];
        };
        SubjectOffering: components["schemas"]["AuditFields"] & {
            id: string;
            class_id: components["schemas"]["ResourceId"];
            subject_id: components["schemas"]["ResourceId"];
            course_id: components["schemas"]["ResourceId"];
            class_name: string;
            subject_name: string;
        };
        TimeSlotInput: {
            name: string;
            shift: components["schemas"]["Shift"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            order: number;
        };
        TimeSlotPatch: {
            name?: string;
            shift?: components["schemas"]["Shift"];
            start_time?: components["schemas"]["LocalTime"];
            end_time?: components["schemas"]["LocalTime"];
            order?: number;
            is_active?: boolean;
        };
        TimeSlot: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            name: string;
            shift: components["schemas"]["Shift"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            order: number;
        };
        TeachingScheduleInput: {
            teacher_id: components["schemas"]["ResourceId"];
            subject_offering_id: components["schemas"]["ResourceId"];
            time_slot_id: components["schemas"]["ResourceId"];
            weekday: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY";
            valid_from?: string | null;
            valid_until?: string | null;
        };
        TeachingSchedulePatch: {
            valid_from?: string | null;
            valid_until?: string | null;
            is_active?: boolean;
        };
        TeachingSchedule: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            teacher_id: components["schemas"]["ResourceId"];
            subject_offering_id: components["schemas"]["ResourceId"];
            time_slot_id: components["schemas"]["ResourceId"];
            weekday: components["schemas"]["Weekday"];
            valid_from?: string | null;
            valid_until?: string | null;
            class_id: components["schemas"]["ResourceId"];
            course_id: components["schemas"]["ResourceId"];
            subject_id: components["schemas"]["ResourceId"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
        };
        ScheduleOccurrence: {
            date: components["schemas"]["LocalDate"];
            subject_offering_id: components["schemas"]["ResourceId"];
            subject_name: string;
            class_id: components["schemas"]["ResourceId"];
            class_name: string;
            course_id: components["schemas"]["ResourceId"];
            course_name: string;
            time_slots: components["schemas"]["TimeSlotSnapshot"][];
            known_conflicts?: components["schemas"]["Conflict"][];
            open_substitution_id?: string | null;
        };
        SubstituteCommitment: {
            substitution_id: components["schemas"]["ResourceId"];
            status: "WAITING_CONFIRMATION" | "CONFIRMED";
            side: "MAIN" | "SWAP";
            date: components["schemas"]["LocalDate"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            subject_name: string;
            class_name: string;
            teacher_name: string;
        };
        TeachingScheduleCommandResult: {
            teaching_schedule: components["schemas"]["TeachingSchedule"];
            review_flagged_count: number;
        };
        AcademicTermInput: {
            year: number;
            semester: 1 | 2;
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
        };
        AcademicTermPatch: {
            start_date?: components["schemas"]["LocalDate"];
            end_date?: components["schemas"]["LocalDate"];
            is_active?: boolean;
        };
        AcademicTerm: components["schemas"]["AuditFields"] & {
            id: string;
            year: number;
            semester: 1 | 2;
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
        };
        CalendarEventInput: {
            type: components["schemas"]["CalendarEventType"];
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
            description: string;
            follows_weekday?: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | null;
        };
        CalendarEventPatch: {
            start_date?: components["schemas"]["LocalDate"];
            end_date?: components["schemas"]["LocalDate"];
            description?: string;
            follows_weekday?: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | null;
            is_active?: boolean;
        };
        CalendarEvent: components["schemas"]["AuditFields"] & {
            id: components["schemas"]["ResourceId"];
            type: components["schemas"]["CalendarEventType"];
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
            description: string;
            follows_weekday?: string | null;
        };
        CalendarEventCommandResult: {
            calendar_event: components["schemas"]["CalendarEvent"];
            review_flagged_count: number;
        };
        TimeSlotSnapshot: {
            time_slot_id: components["schemas"]["ResourceId"];
            name: string;
            shift: components["schemas"]["Shift"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            order: number;
        };
        ClassSwapInput: {
            swap_teacher_id: components["schemas"]["ResourceId"];
            swap_subject_offering_id: components["schemas"]["ResourceId"];
            swap_date: components["schemas"]["LocalDate"];
            swap_time_slot_ids: components["schemas"]["ResourceId"][];
        };
        ClassSwap: {
            swap_teacher_id: components["schemas"]["ResourceId"];
            swap_teacher_name: string;
            swap_subject_offering_id: components["schemas"]["ResourceId"];
            swap_course_id: components["schemas"]["ResourceId"];
            swap_course_name: string;
            swap_class_id: components["schemas"]["ResourceId"];
            swap_class_name: string;
            swap_class_year?: number;
            swap_subject_id: components["schemas"]["ResourceId"];
            swap_subject_name: string;
            swap_date: components["schemas"]["LocalDate"];
            swap_time_slots: components["schemas"]["TimeSlotSnapshot"][];
            swap_start_time?: components["schemas"]["LocalTime"];
            swap_end_time?: components["schemas"]["LocalTime"];
        };
        CreateSubstitutionRequest: {
            requester_id?: components["schemas"]["ResourceId"];
            subject_offering_id: components["schemas"]["ResourceId"];
            substitution_date: components["schemas"]["LocalDate"];
            time_slot_ids: components["schemas"]["ResourceId"][];
            justification: components["schemas"]["Justification"];
            substitution_type: components["schemas"]["SubstitutionType"];
            has_activity_declaration: boolean;
            substitute_teacher_id?: string | null;
            class_swap?: components["schemas"]["ClassSwapInput"] | null;
        };
        UpdateSubstitutionRequest: {
            subject_offering_id?: components["schemas"]["ResourceId"];
            substitution_date?: components["schemas"]["LocalDate"];
            time_slot_ids?: components["schemas"]["ResourceId"][];
            justification?: components["schemas"]["Justification"];
            substitution_type?: components["schemas"]["SubstitutionType"];
            has_activity_declaration?: boolean;
            substitute_teacher_id?: string | null;
            class_swap?: components["schemas"]["ClassSwapInput"] | null;
        };
        ChangeSubstituteRequest: {
            substitute_teacher_id: string | null;
            class_swap?: components["schemas"]["ClassSwapInput"] | null;
            has_activity_declaration?: boolean;
        };
        DeclineRequest: {
            decline_reason: components["schemas"]["Reason"];
        };
        WithdrawRequest: {
            reason: components["schemas"]["Reason"];
        };
        CandidatesRequest: {
            mode: "SUBSTITUTE" | "SWAP";
            requester_id?: components["schemas"]["ResourceId"];
            subject_offering_id: components["schemas"]["ResourceId"];
            date: components["schemas"]["LocalDate"];
            time_slot_ids: components["schemas"]["ResourceId"][];
            exclude_substitution_id?: components["schemas"]["ResourceId"];
        };
        Candidate: {
            teacher_id: components["schemas"]["ResourceId"];
            name: string;
            email: string;
            photo_url?: string | null;
            available: boolean;
            reason_code?: components["schemas"]["ConflictCode"] | null;
            reason_message?: string | null;
            conflict?: components["schemas"]["Conflict"] | null;
        };
        CancelRequest: {
            cancellation_reason: components["schemas"]["Reason"];
        };
        ValidateSubstitutionRequest: {
            substitution_id?: components["schemas"]["ResourceId"];
            requester_id?: components["schemas"]["ResourceId"];
            subject_offering_id?: components["schemas"]["ResourceId"];
            substitution_date?: components["schemas"]["LocalDate"];
            time_slot_ids?: components["schemas"]["ResourceId"][];
            substitution_type?: components["schemas"]["SubstitutionType"];
            substitute_teacher_id?: string | null;
            class_swap?: components["schemas"]["ClassSwapInput"] | null;
        };
        ValidationResult: {
            valid: boolean;
            conflicts: components["schemas"]["Conflict"][];
            field_errors?: components["schemas"]["FieldError"][];
            requires_reconfirmation: boolean;
        };
        SubstitutionSummary: {
            id: components["schemas"]["ResourceId"];
            requester_id: components["schemas"]["ResourceId"];
            requester_name: string;
            substitute_teacher_id?: string | null;
            substitute_teacher_name?: string | null;
            substitution_date: components["schemas"]["LocalDate"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            time_slots: components["schemas"]["TimeSlotSnapshot"][];
            status: components["schemas"]["SubstitutionStatus"];
            substitution_type: components["schemas"]["SubstitutionType"];
            swap_date?: string | null;
            swap_start_time?: string | null;
            swap_end_time?: string | null;
            review_required: boolean;
            version: number;
            leave?: components["schemas"]["Leave"] | null;
        };
        Substitution: components["schemas"]["SubstitutionSummary"] & {
            created_by_id: components["schemas"]["ResourceId"];
            created_by_name: string;
            updated_by_id?: string | null;
            subject_offering_id: components["schemas"]["ResourceId"];
            course_id: components["schemas"]["ResourceId"];
            course_name: string;
            course_acronym?: string | null;
            class_id: components["schemas"]["ResourceId"];
            class_name: string;
            class_year?: number;
            class_semester?: number | null;
            subject_id: components["schemas"]["ResourceId"];
            subject_name: string;
            justification: string | null;
            justification_visible: boolean;
            last_release?: components["schemas"]["LastRelease"] | null;
            has_activity_declaration: boolean;
            activity_declared_by_id?: string | null;
            activity_declared_at?: string | null;
            class_swap?: components["schemas"]["ClassSwap"] | null;
            dependents?: components["schemas"]["DependentRef"][];
            relies_on_ids?: components["schemas"]["ResourceId"][];
            review_reason_code?: components["schemas"]["ReviewReasonCode"] | null;
            review_side?: "MAIN" | "SWAP" | null;
            review_flagged_at?: string | null;
            origin: "APP" | "IMPORT";
            created_at: string;
            updated_at: string;
            confirmed_at?: string | null;
            confirmed_by_id?: string | null;
            confirmed_by_name?: string | null;
            reopened_at?: string | null;
            reopened_by_id?: string | null;
            reopened_by_name?: string | null;
            cancelled_at?: string | null;
            cancelled_by_id?: string | null;
            cancelled_by_name?: string | null;
            cancellation_reason?: string | null;
            cancellation_reason_code?: "REQUESTER_DEACTIVATED" | null;
        };
        DependentRef: {
            substitution_id: components["schemas"]["ResourceId"];
            teacher_name: string;
            requester_id: components["schemas"]["ResourceId"];
            requester_name: string;
            substitute_id: string | null;
            substitute_name: string | null;
            status: components["schemas"]["SubstitutionStatus"];
            substitution_date: components["schemas"]["LocalDate"];
            start_time: components["schemas"]["LocalTime"];
            end_time: components["schemas"]["LocalTime"];
            class_name: string;
        };
        LastRelease: {
            kind: "DECLINED" | "WITHDRAWN";
            teacher_id: components["schemas"]["ResourceId"];
            teacher_name: string;
            reason: string;
            released_at: string;
            acted_by_id?: string | null;
            acted_by_name?: string | null;
        };
        SubstitutionCommandResult: {
            substitution: components["schemas"]["Substitution"];
            requires_reconfirmation: boolean;
            acted_on_behalf?: boolean;
            substitute_dropped?: boolean;
        };
        SubstitutionPage: {
            items: components["schemas"]["SubstitutionSummary"][];
            next_cursor?: string | null;
        };
        Leave: {
            id: components["schemas"]["ResourceId"];
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
            lesson_count?: number;
            status_counts?: components["schemas"]["LeaveStatusCounts"];
        };
        LeaveStatusCounts: {
            pending_substitute: number;
            waiting_confirmation: number;
            confirmed: number;
            completed: number;
            cancelled: number;
        };
        CreateLeaveRequest: {
            requester_id?: components["schemas"]["ResourceId"];
            start_date: components["schemas"]["LocalDate"];
            end_date: components["schemas"]["LocalDate"];
            justification: components["schemas"]["Justification"];
            has_activity_declaration: boolean;
            lessons: components["schemas"]["LeaveLessonInput"][];
        };
        LeaveLessonInput: {
            subject_offering_id: components["schemas"]["ResourceId"];
            substitution_date: components["schemas"]["LocalDate"];
            time_slot_ids: components["schemas"]["ResourceId"][];
            substitution_type: components["schemas"]["SubstitutionType"];
            substitute_teacher_id?: string | null;
            class_swap?: components["schemas"]["ClassSwapInput"] | null;
        };
        CreateLeaveResult: {
            leave: components["schemas"]["Leave"] | null;
            results: components["schemas"]["LeaveLessonResult"][];
        };
        LeaveCommandResult: {
            results: components["schemas"]["LeaveLessonResult"][];
        };
        LeaveLessonOutcome: "DONE" | "SKIPPED" | "FAILED";
        LeaveLessonDrop: "SUBSTITUTE" | "SWAP";
        LeaveLessonResult: {
            outcome: components["schemas"]["LeaveLessonOutcome"];
            substitution_id: string | null;
            substitution: components["schemas"]["SubstitutionSummary"] | null;
            dropped: components["schemas"]["LeaveLessonDrop"] | null;
            dropped_teacher_id: string | null;
            dropped_teacher_name: string | null;
            problem: components["schemas"]["LessonProblem"] | null;
        };
        LessonProblem: {
            code: components["schemas"]["ProblemCode"];
            conflicts: components["schemas"]["Conflict"][];
            errors: components["schemas"]["FieldError"][];
        };
        AcceptLeaveRequest: {
            items: {
                substitution_id: components["schemas"]["ResourceId"];
                version: number;
            }[];
        };
        LeaveJustificationRequest: {
            justification: components["schemas"]["Justification"];
            has_activity_declaration: boolean;
        };
        Dashboard: {
            period_start: components["schemas"]["LocalDate"];
            period_end: components["schemas"]["LocalDate"];
            previous_period_start: components["schemas"]["LocalDate"];
            previous_period_end: components["schemas"]["LocalDate"];
            total_count: number;
            current_count: number;
            previous_count: number;
            current_period_in_progress?: boolean;
            overdue_count?: number;
            term_id?: string | null;
            delta_percent?: number | null;
            requesters_count: number;
            requesters: {
                teacher_id: components["schemas"]["ResourceId"];
                teacher_name: string;
                count: number;
            }[];
            teacher?: {
                teacher_id: components["schemas"]["ResourceId"];
                teacher_name: string;
                requested_count: number;
                performed_count: number;
            } | null;
            class_swap_count: number;
            previous_class_swap_count: number;
            bucket: "DAY" | "WEEK" | "MONTH";
            series: {
                bucket_start: components["schemas"]["LocalDate"];
                count: number;
            }[];
        };
        DashboardPending: {
            without_substitute_count: number;
            overdue_count: number;
            review_required_count: number;
            next_without_substitute: {
                date: components["schemas"]["LocalDate"];
                start_time: components["schemas"]["LocalTime"];
            } | null;
        };
        ImportJob: {
            id: components["schemas"]["ResourceId"];
            import_type: components["schemas"]["ImportType"];
            status: "UPLOADED" | "VALIDATED" | "CONFIRMED" | "COMPLETED" | "FAILED";
            file_name: string | null;
            total_rows: number;
            valid_rows: number;
            error_rows: number;
            new_rows: number;
            update_rows: number;
            persisted_rows: number;
            preview: components["schemas"]["ImportRow"][];
            created_at: string;
            updated_at: string;
        };
        ImportRow: {
            row_number: number;
            data: {
                [key: string]: string | null;
            };
            action?: "CREATE" | "UPDATE" | "SKIP";
            errors: {
                column: string;
                code: string;
                message: string;
            }[];
        };
        JobResult: {
            started_at: string;
            finished_at: string;
            completed_substitutions?: number;
            notifications_sent?: number;
            notifications_failed?: number;
            reminders_created?: number;
            maintenance_tasks_done?: number;
            review_flagged_count?: number;
            starting_soon_reminders_created?: number;
            substitute_needed_tasks_done?: number;
            achievements_evaluated?: number;
            achievements_unlocked?: number;
        };
    };
    responses: {
        Unauthenticated: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        Forbidden: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        NotFound: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        ValidationError: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["ValidationProblem"];
            };
        };
        ScheduleConflictOrState: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["ConflictProblem"];
            };
        };
        DuplicateOrInactive: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        InactiveReference: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        Duplicate: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        VersionMismatch: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        PreconditionRequired: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        AcademicDeactivationImpactOk: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/json": {
                    future_substitutions_count: number;
                };
            };
        };
        BusinessRuleViolation: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["RuleProblem"];
            };
        };
        BusinessRuleOrIdempotency: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["RuleProblem"];
            };
        };
        TeachingScheduleConflict: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["TeachingScheduleConflictProblem"];
            };
        };
        CalendarConflict: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        RateLimited: {
            headers: {
                "Retry-After"?: number;
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        AppVersionUnsupported: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        UnexpectedError: {
            headers: {
                [name: string]: unknown;
            };
            content: {
                "application/problem+json": components["schemas"]["Problem"];
            };
        };
        SubstitutionCommandOk: {
            headers: {
                ETag: components["headers"]["ETag"];
                [name: string]: unknown;
            };
            content: {
                "application/json": components["schemas"]["SubstitutionCommandResult"];
            };
        };
    };
    parameters: {
        UserId: components["schemas"]["ResourceId"];
        ResourceId: components["schemas"]["ResourceId"];
        SubstitutionId: components["schemas"]["ResourceId"];
        IfMatch: string;
        IdempotencyKey: string;
        LeaveIdempotencyKey: string;
        LeaveId: components["schemas"]["ResourceId"];
        Cursor: string;
        Limit: number;
    };
    requestBodies: never;
    headers: {
        ETag: string;
    };
    pathItems: never;
}
export type $defs = Record<string, never>;
export interface operations {
    getHealth: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["HealthStatus"];
                };
            };
            503: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["HealthStatus"];
                };
            };
        };
    };
    startSession: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Me"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            default: components["responses"]["UnexpectedError"];
        };
    };
    getMe: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Me"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            default: components["responses"]["UnexpectedError"];
        };
    };
    acceptTerms: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TermsAcceptanceRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Me"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            default: components["responses"]["UnexpectedError"];
        };
    };
    registerDevice: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                installation_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DeviceRequest"];
            };
        };
        responses: {
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    unregisterDevice: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                installation_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            401: components["responses"]["Unauthenticated"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getMyAchievements: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Achievements"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            default: components["responses"]["UnexpectedError"];
        };
    };
    markAchievementsCelebrated: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CelebratedAchievementsRequest"];
            };
        };
        responses: {
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            default: components["responses"]["UnexpectedError"];
        };
    };
    createUser: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateUserRequest"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["User"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateUser: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["UpdateUserRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["User"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    getUserDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserDeactivationImpact"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    resetUserAccess: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                user_id: components["parameters"]["UserId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createCourse: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CourseInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Course"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["Duplicate"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateCourse: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["CoursePatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Course"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["Duplicate"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createClass: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ClassInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SchoolClass"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["DuplicateOrInactive"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateClass: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["ClassPatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SchoolClass"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["DuplicateOrInactive"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createSubject: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SubjectInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Subject"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["Duplicate"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateSubject: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["SubjectPatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Subject"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["Duplicate"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createSubjectOffering: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SubjectOfferingInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SubjectOffering"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["DuplicateOrInactive"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateSubjectOffering: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["ActivePatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SubjectOffering"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["InactiveReference"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createTimeSlot: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TimeSlotInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TimeSlot"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["Duplicate"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateTimeSlot: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["TimeSlotPatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TimeSlot"];
                };
            };
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TimeSlot"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["Duplicate"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createTeachingSchedule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TeachingScheduleInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TeachingScheduleCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["TeachingScheduleConflict"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateTeachingSchedule: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["TeachingSchedulePatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TeachingScheduleCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["TeachingScheduleConflict"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createAcademicTerm: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AcademicTermInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AcademicTerm"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["CalendarConflict"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateAcademicTerm: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["AcademicTermPatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AcademicTerm"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["CalendarConflict"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createCalendarEvent: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CalendarEventInput"];
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CalendarEventCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["CalendarConflict"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateCalendarEvent: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["CalendarEventPatch"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CalendarEventCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["CalendarConflict"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    getCourseDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getClassDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getSubjectDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getSubjectOfferingDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getTimeSlotDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getTeachingScheduleDeactivationImpact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: components["parameters"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["AcademicDeactivationImpactOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    listTeacherScheduleOccurrences: {
        parameters: {
            query: {
                date_from: string;
                date_to: string;
                class_id?: components["schemas"]["ResourceId"];
                for_substitution_id?: string;
                substitute_commitments?: boolean;
            };
            header?: never;
            path: {
                teacher_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        items: components["schemas"]["ScheduleOccurrence"][];
                        substitute_commitments?: components["schemas"]["SubstituteCommitment"][];
                    };
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    searchSubstitutions: {
        parameters: {
            query?: {
                date_from?: string;
                date_to?: string;
                teacher_id?: components["schemas"]["ResourceId"];
                course_id?: components["schemas"]["ResourceId"];
                class_id?: components["schemas"]["ResourceId"];
                subject_id?: components["schemas"]["ResourceId"];
                status?: components["schemas"]["SubstitutionStatus"][];
                substitution_type?: components["schemas"]["SubstitutionType"];
                overdue?: boolean;
                review_required?: boolean;
                leave_id?: components["schemas"]["ResourceId"];
                group_leaves?: boolean;
                cursor?: components["parameters"]["Cursor"];
                limit?: components["parameters"]["Limit"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SubstitutionPage"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    createSubstitution: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: components["parameters"]["IdempotencyKey"];
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateSubstitutionRequest"];
            };
        };
        responses: {
            201: {
                headers: {
                    ETag: components["headers"]["ETag"];
                    Location?: string;
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Substitution"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            409: components["responses"]["ScheduleConflictOrState"];
            422: components["responses"]["BusinessRuleOrIdempotency"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    listSubstituteCandidates: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CandidatesRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        items: components["schemas"]["Candidate"][];
                    };
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    validateSubstitutionDraft: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ValidateSubstitutionRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getSubstitution: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    ETag: components["headers"]["ETag"];
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Substitution"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/merge-patch+json": components["schemas"]["UpdateSubstitutionRequest"];
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    changeSubstitute: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ChangeSubstituteRequest"];
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    removeSubstitute: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateJustification: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": {
                    justification: components["schemas"]["Justification"];
                    has_activity_declaration?: boolean;
                };
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    acceptSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    volunteerForSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    declineSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DeclineRequest"];
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    withdrawSubstitute: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WithdrawRequest"];
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    cancelSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CancelRequest"];
            };
        };
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    reopenSubstitution: {
        parameters: {
            query?: never;
            header: {
                "If-Match": components["parameters"]["IfMatch"];
            };
            path: {
                substitution_id: components["parameters"]["SubstitutionId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: components["responses"]["SubstitutionCommandOk"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: components["responses"]["ScheduleConflictOrState"];
            412: components["responses"]["VersionMismatch"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            428: components["responses"]["PreconditionRequired"];
            429: components["responses"]["RateLimited"];
        };
    };
    createLeave: {
        parameters: {
            query?: never;
            header: {
                "Idempotency-Key": components["parameters"]["LeaveIdempotencyKey"];
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateLeaveRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CreateLeaveResult"];
                };
            };
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CreateLeaveResult"];
                };
            };
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["ValidationProblem"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            422: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["RuleProblem"];
                };
            };
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    acceptLeaveLessons: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AcceptLeaveRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["LeaveCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    cancelLeave: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CancelRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["LeaveCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    updateLeaveJustification: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                leave_id: components["parameters"]["LeaveId"];
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LeaveJustificationRequest"];
            };
        };
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["LeaveCommandResult"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    markAllNotificationsRead: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            401: components["responses"]["Unauthenticated"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getDashboard: {
        parameters: {
            query: {
                period: "WEEK" | "MONTH" | "SEMESTER" | "YEAR" | "CUSTOM";
                date_from?: string;
                date_to?: string;
                teacher_id?: components["schemas"]["ResourceId"];
                course_id?: components["schemas"]["ResourceId"];
                class_id?: components["schemas"]["ResourceId"];
                subject_id?: components["schemas"]["ResourceId"];
                substitution_type?: components["schemas"]["SubstitutionType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Dashboard"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            422: components["responses"]["BusinessRuleViolation"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getDashboardPending: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DashboardPending"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getExportSummary: {
        parameters: {
            query?: {
                date_from?: string;
                date_to?: string;
                teacher_id?: components["schemas"]["ResourceId"];
                course_id?: components["schemas"]["ResourceId"];
                class_id?: components["schemas"]["ResourceId"];
                subject_id?: components["schemas"]["ResourceId"];
                status?: components["schemas"]["SubstitutionStatus"][];
                include_cancelled?: boolean;
                substitution_type?: components["schemas"]["SubstitutionType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        total_count: number;
                    };
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    exportSubstitutionsCsv: {
        parameters: {
            query?: {
                date_from?: string;
                date_to?: string;
                teacher_id?: components["schemas"]["ResourceId"];
                course_id?: components["schemas"]["ResourceId"];
                class_id?: components["schemas"]["ResourceId"];
                subject_id?: components["schemas"]["ResourceId"];
                status?: components["schemas"]["SubstitutionStatus"][];
                include_cancelled?: boolean;
                substitution_type?: components["schemas"]["SubstitutionType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    "Content-Disposition"?: string;
                    [name: string]: unknown;
                };
                content: {
                    "text/csv; charset=utf-8": string;
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    startImport: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    file: string;
                    import_type: components["schemas"]["ImportType"];
                };
            };
        };
        responses: {
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ImportJob"];
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getImport: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ImportJob"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    listImportRows: {
        parameters: {
            query?: {
                only_errors?: boolean;
                cursor?: components["parameters"]["Cursor"];
                limit?: components["parameters"]["Limit"];
            };
            header?: never;
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        items: components["schemas"]["ImportRow"][];
                        next_cursor?: string | null;
                    };
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    confirmImport: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: components["parameters"]["IdempotencyKey"];
            };
            path: {
                import_id: components["schemas"]["ResourceId"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ImportJob"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            404: components["responses"]["NotFound"];
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    getImportTemplate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                import_type: components["schemas"]["ImportType"];
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/csv; charset=utf-8": string;
                };
            };
            400: components["responses"]["ValidationError"];
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    runTick: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["JobResult"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
        };
    };
    runDailyReminder: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["JobResult"];
                };
            };
            401: components["responses"]["Unauthenticated"];
            403: components["responses"]["Forbidden"];
            426: components["responses"]["AppVersionUnsupported"];
            429: components["responses"]["RateLimited"];
            503: components["responses"]["UnexpectedError"];
        };
    };
}
