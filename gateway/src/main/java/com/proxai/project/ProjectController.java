package com.proxai.project;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.proxai.common.RefusedException;
import com.proxai.project.ApiKeyRepository.ApiKey;
import com.proxai.project.ProjectRepository.Member;
import com.proxai.project.ProjectRepository.Project;
import com.proxai.security.Caller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** For the dashboard: projects, their API keys and their members. */
@RestController
public class ProjectController {

    public record Name(@NotBlank(message = "name is required") String name) {
    }

    public record Email(@NotBlank(message = "email is required") String email) {
    }

    private final ProjectService service;
    private final ProjectRepository projects;
    private final ApiKeyService keyService;
    private final ApiKeyRepository keys;

    public ProjectController(ProjectService service, ProjectRepository projects, ApiKeyService keyService,
                             ApiKeyRepository keys) {
        this.service = service;
        this.projects = projects;
        this.keyService = keyService;
        this.keys = keys;
    }

    @GetMapping("/account/projects")
    public List<Project> myProjects(@RequestAttribute long userId) {
        return projects.findByUser(userId);
    }

    @PostMapping("/account/projects")
    public Project create(@RequestAttribute long userId, @Valid @RequestBody Name project) {
        return service.create(project.name(), userId);
    }

    @GetMapping("/api/keys")
    public List<ApiKey> keys(@RequestAttribute Caller caller) {
        return keys.findActiveByProject(caller.projectId());
    }

    @PostMapping("/api/keys")
    public Map<String, String> createKey(@RequestAttribute Caller caller, @Valid @RequestBody Name key) {
        return Map.of("key", keyService.create(caller.projectId(), key.name()));
    }

    @DeleteMapping("/api/keys/{id}")
    public void revokeKey(@RequestAttribute Caller caller, @PathVariable long id) {
        caller.mustBeOwner();
        if (!keys.revoke(caller.projectId(), id)) {
            throw new RefusedException(HttpStatus.NOT_FOUND, "This project has no such key");
        }
    }

    @GetMapping("/api/members")
    public List<Member> members(@RequestAttribute Caller caller) {
        return projects.findMembers(caller.projectId());
    }

    @PostMapping("/api/members")
    public void addMember(@RequestAttribute Caller caller, @Valid @RequestBody Email member) {
        caller.mustBeOwner();
        service.addMember(caller.projectId(), member.email());
    }

    @DeleteMapping("/api/members/{memberId}")
    public void removeMember(@RequestAttribute Caller caller, @RequestAttribute long userId, @PathVariable long memberId) {
        caller.mustBeOwner();
        service.removeMember(caller.projectId(), memberId, userId);
    }
}
