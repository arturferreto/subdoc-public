import { useMemo } from 'react';

import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

interface ListState {
  status: string;
  items?: readonly { id: string; isActive: boolean }[];
}

export function inactiveOf(state: ListState): ReadonlySet<string> {
  return new Set(
    state.status === 'ready'
      ? (state.items ?? []).filter((item) => !item.isActive).map((item) => item.id)
      : [],
  );
}

export function useInactive(catalogs = false) {
  const repositories = useRepositories();
  const teachers = useLiveList(repositories.teacherDirectory, true);
  const courses = useLiveList(repositories.courses, catalogs);
  const classes = useLiveList(repositories.classes, catalogs);
  const subjects = useLiveList(repositories.subjects, catalogs);
  return {
    teachers: useMemo(() => inactiveOf(teachers.state), [teachers.state]),
    courses: useMemo(() => inactiveOf(courses.state), [courses.state]),
    classes: useMemo(() => inactiveOf(classes.state), [classes.state]),
    subjects: useMemo(() => inactiveOf(subjects.state), [subjects.state]),
  };
}
