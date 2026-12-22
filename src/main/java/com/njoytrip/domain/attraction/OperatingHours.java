package com.njoytrip.domain.attraction;

import static com.njoytrip.domain.attraction.VisitAvailability.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.regex.Pattern;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class OperatingHours {

	private static final long NANOS_PER_MINUTE = 60_000_000_000L;
	private static final long NANOS_PER_HOUR = 60 * NANOS_PER_MINUTE;
	private static final long NANOS_PER_DAY = 24 * NANOS_PER_HOUR;
	private static final String DAYS = "월화수목금토일";
	private static final String DAY = "[" + DAYS + "](?:요일)?";
	private static final Pattern DAY_RANGE = Pattern.compile("(" + DAY + ")(?:\\s*[~～-]\\s*(" + DAY + "))?");
	private static final Pattern FIXED_DATE = Pattern.compile("(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
	private static final String TIME = "([01]?\\d|2[0-4]):([0-5]\\d)";
	private static final Pattern RANGE = Pattern.compile(TIME + "\\s*[~～\\-–—]\\s*" + TIME);
	private static final Pattern OPENING = Pattern.compile("^(.*?)(" + RANGE.pattern() + ".*)$");
	private static final Pattern BREAK_CLAUSE = Pattern.compile("(.*?)(?:\\(|\\s*-\\s*)?\\s*"
		+ "(?:브레이크\\s*타임|휴게\\s*시간|준비\\s*시간)\\s*:?\\s*(.+?)\\s*\\)?");
	private static final Pattern CLOSURE_EXCEPTION = Pattern.compile("경우|다음\\s*날|변동|제외|대체|예외");
	private static final Pattern NO_CLOSURE = Pattern.compile("연중\\s*무휴|휴무\\s*없음|없음|무휴");
	private static final Pattern ALWAYS_OPEN = Pattern.compile("상시\\s*(?:개방|개장|운영)|24\\s*시간(?:\\s*(?:영업|운영|개방))?");
	private static final Pattern FULL_YEAR = Pattern.compile("연중|봄\\s*,\\s*여름\\s*,\\s*가을\\s*,\\s*겨울");

	static VisitAvailability verify(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end) {
		if (date == null || start == null || end == null || !start.isBefore(end)) {
			return INVALID_TIME;
		}
		return verify(info, date, new Window(start.toNanoOfDay(), end.toNanoOfDay()));
	}

	static VisitAvailability verifyDay(OperatingInfo info, LocalDate date) {
		return date == null ? INVALID_TIME : verify(info, date, null);
	}

	private static VisitAvailability verify(OperatingInfo info, LocalDate date, Window visit) {
		if (info == null) {
			return NEEDS_CONFIRMATION;
		}

		var closure = closureOn(normalize(info.closedDays()), date);
		if (closure != AVAILABLE) {
			return closure;
		}
		if (!isYearRound(normalize(info.operatingPeriod()))) {
			return NEEDS_CONFIRMATION;
		}

		var schedule = scheduleFor(normalize(info.operatingHours()), date.getDayOfWeek());
		if (schedule == null || schedule.openings().isEmpty()) {
			return NEEDS_CONFIRMATION;
		}
		return visit == null ? AVAILABLE : schedule.verify(visit);
	}

	private static boolean isYearRound(String period) {
		return period.isEmpty() || FULL_YEAR.matcher(period).matches()
			|| ALWAYS_OPEN.matcher(period).matches() || NO_CLOSURE.matcher(period).matches();
	}

	private static VisitAvailability closureOn(String text, LocalDate date) {
		if (NO_CLOSURE.matcher(text).matches()) {
			return AVAILABLE;
		}
		if (CLOSURE_EXCEPTION.matcher(text).find()) {
			return NEEDS_CONFIRMATION;
		}
		boolean unknown = false;
		for (String entry : text.split("[,·/\\n]+", -1)) {
			String rule = entry.strip();
			var fixedDate = FIXED_DATE.matcher(rule);
			if (fixedDate.matches()) {
				int month = Integer.parseInt(fixedDate.group(1));
				int day = Integer.parseInt(fixedDate.group(2));
				if (month == date.getMonthValue() && day == date.getDayOfMonth()) {
					return CLOSED_DAY;
				}
				unknown |= month < 1 || month > 12 || day < 1 || day > Month.of(month).maxLength();
			} else {
				var days = namedDays(rule.replaceFirst("^매주\\s*", ""));
				if (days == null) {
					unknown = true;
				} else if (days.contains(date.getDayOfWeek())) {
					return CLOSED_DAY;
				}
			}
		}
		return unknown ? NEEDS_CONFIRMATION : AVAILABLE;
	}

	private static Schedule scheduleFor(String text, DayOfWeek day) {
		var openings = new ArrayList<Window>();
		var breaks = new ArrayList<Window>();
		for (String line : text.split("[\\n;]+")) {
			String hours = line.strip().replaceFirst("^[-•]\\s*", "");
			var breakClause = BREAK_CLAUSE.matcher(hours);
			List<Window> pauses = List.of();
			if (breakClause.matches()) {
				pauses = windows(breakClause.group(2));
				if (pauses.isEmpty()) {
					return null;
				}
				hours = breakClause.group(1).strip();
				if (hours.isEmpty()) {
					breaks.addAll(pauses);
					continue;
				}
			}
			var dailyOpenings = openingsOn(hours, day);
			if (dailyOpenings == null) {
				return null;
			}
			if (!dailyOpenings.isEmpty()) {
				openings.addAll(dailyOpenings);
				breaks.addAll(pauses);
			}
		}
		return new Schedule(openings, breaks);
	}

	private static List<Window> openingsOn(String hours, DayOfWeek day) {
		if (ALWAYS_OPEN.matcher(hours).matches()) {
			return List.of(new Window(0, NANOS_PER_DAY));
		}
		var opening = OPENING.matcher(hours);
		if (!opening.matches()) {
			return null;
		}
		var days = daysFor(opening.group(1).strip().replaceFirst("[:\\s-]+$", ""));
		var ranges = windows(opening.group(2));
		if (days == null || ranges.isEmpty()) {
			return null;
		}
		return days.contains(day) ? ranges : List.of();
	}

	private static EnumSet<DayOfWeek> daysFor(String label) {
		return switch (label) {
			case "", "매일" -> EnumSet.allOf(DayOfWeek.class);
			case "평일", "주중" -> EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
			case "주말" -> EnumSet.range(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
			default -> namedDays(label);
		};
	}

	private static EnumSet<DayOfWeek> namedDays(String label) {
		var days = EnumSet.noneOf(DayOfWeek.class);
		for (String part : label.split("[,·/]")) {
			var match = DAY_RANGE.matcher(part.strip());
			if (!match.matches()) {
				return null;
			}
			int first = DAYS.indexOf(match.group(1).charAt(0));
			int last = first;
			if (match.group(2) != null) {
				last = DAYS.indexOf(match.group(2).charAt(0));
			}
			int count = Math.floorMod(last - first, DAYS.length()) + 1;
			for (int offset = 0; offset < count; offset++) {
				days.add(DayOfWeek.of((first + offset) % DAYS.length() + 1));
			}
		}
		return days;
	}

	private static List<Window> windows(String text) {
		var windows = new ArrayList<Window>();
		for (String part : text.split("[,/·]", -1)) {
			var range = RANGE.matcher(part.strip());
			if (!range.matches()) {
				return List.of();
			}
			long start = nanos(range.group(1), range.group(2));
			long end = nanos(range.group(3), range.group(4));
			if (start >= end || end > NANOS_PER_DAY) {
				return List.of();
			}
			windows.add(new Window(start, end));
		}
		return windows;
	}

	private static long nanos(String hours, String minutes) {
		return Integer.parseInt(hours) * NANOS_PER_HOUR + Integer.parseInt(minutes) * NANOS_PER_MINUTE;
	}

	private static String normalize(String text) {
		return text == null ? "" : text.replaceAll("(?i)<br\\s*/?>", "\n").replace("&nbsp;", " ").replace('\u00a0', ' ').strip();
	}

	private record Schedule(List<Window> openings, List<Window> breaks) {

		VisitAvailability verify(Window visit) {
			if (openings.stream().noneMatch(window -> window.contains(visit))) {
				return OUTSIDE_OPERATING_HOURS;
			}
			return breaks.stream().anyMatch(window -> window.overlaps(visit)) ? BREAK_TIME : AVAILABLE;
		}
	}

	private record Window(long start, long end) {

		boolean contains(Window visit) {
			return start <= visit.start && visit.end <= end;
		}

		boolean overlaps(Window visit) {
			return start < visit.end && visit.start < end;
		}
	}
}
