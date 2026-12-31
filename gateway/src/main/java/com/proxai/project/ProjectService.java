package com.proxai.project;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proxai.account.UserRepository;
import com.proxai.common.RefusedException;
import com.proxai.project.ProjectRepository.Project;
import com.proxai.security.Role;

@Service
public class ProjectService {

    private final ProjectRepository projects;
    private final UserRepository users;

    public ProjectService(ProjectRepository projects, UserRepository users) {
        this.projects = projects;
        this.users = users;
    }

    /** Whoever creates a project owns it. The transaction makes sure that no project is left without an owner. */
    @Transactional
    public Project create(String name, long userId) {
        long id = projects.create(name);
        projects.addMember(id, userId, Role.OWNER);
        return new Project(id, name, Role.OWNER);
    }

    public void addMember(long projectId, String email) {
        var user = users.findByEmail(email).orElseThrow(() -> new RefusedException(HttpStatus.NOT_FOUND,
                "Nobody has an account with this email. The person must register first."));
        projects.addMember(projectId, user.id(), Role.MEMBER);
    }

    public void removeMember(long projectId, long memberId, long ownUserId) {
        if (memberId == ownUserId) {
            throw new RefusedException(HttpStatus.BAD_REQUEST, "You cannot remove yourself");  // so an owner always stays
        }
        projects.removeMember(projectId, memberId);
    }
}
